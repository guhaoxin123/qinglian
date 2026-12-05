package main

/*
#include <string.h>
*/
import "C"

import (
	"context"
	"errors"
	"io"
	"net"
	"net/netip"
	"strconv"
	"sync"
	"time"

	"github.com/metacubex/mihomo/component/resolver"
	MC "github.com/metacubex/mihomo/constant"
	"github.com/metacubex/sing-shadowsocks/shadowaead"
	M "github.com/metacubex/sing/common/metadata"
	N "github.com/metacubex/sing/common/network"
	"github.com/miekg/dns"
	"github.com/sirupsen/logrus"
)

// Android cgo resolves proxy hosts through Bionic's system resolver. No public
// controller, tun, background updates, geodata, profile fetching or files here.
type systemResolver struct{}
func (systemResolver) lookup(ctx context.Context, network, host string) ([]netip.Addr, error) {
	a, err := net.DefaultResolver.LookupNetIP(ctx, network, host)
	if err != nil { return nil, err }
	for i := range a { a[i] = a[i].Unmap() }
	return a, nil
}
func (r systemResolver) LookupIP(c context.Context, h string) ([]netip.Addr, error) { return r.lookup(c, "ip", h) }
func (r systemResolver) LookupIPv4(c context.Context, h string) ([]netip.Addr, error) { return r.lookup(c, "ip4", h) }
func (r systemResolver) LookupIPv6(c context.Context, h string) ([]netip.Addr, error) { return r.lookup(c, "ip6", h) }
func (systemResolver) ResolveECH(context.Context, string) ([]byte, error) { return nil, errors.New("ECH disabled") }
func (systemResolver) ExchangeContext(context.Context, *dns.Msg) (*dns.Msg, error) { return nil, errors.New("raw DNS disabled") }
func (systemResolver) Invalid() bool { return true }
func (systemResolver) ClearCache() {}
func (systemResolver) ResetConnection() {}
func init() { resolver.SystemResolver = systemResolver{}; resolver.DisableIPv6 = true; logrus.SetOutput(io.Discard) }

var lifecycle sync.Mutex
var active *bridge
var errRunning = errors.New("protocol bridge is already running")
var errLimit = errors.New("protocol bridge resource limit")

// Limits are internal, not JSON options. Smaller values can be used by synthetic
// tests without sleeps of a minute. Production always uses defaultBridgeLimits.
type bridgeLimits struct {
	connections int
	udpFlows int
	udpPerSource int
	udpQueue int
	queuedBytes int
	dialTimeout time.Duration
	handshakeTimeout time.Duration
	writeTimeout time.Duration
	idleTimeout time.Duration
}
func defaultBridgeLimits() bridgeLimits {
	return bridgeLimits{connections: 256, udpFlows: 128, udpPerSource: 64, udpQueue: 8,
		queuedBytes: 4 * 1024 * 1024, dialTimeout: 15 * time.Second,
		handshakeTimeout: 10 * time.Second, writeTimeout: 15 * time.Second, idleTimeout: 60 * time.Second}
}

type bridge struct {
	ctx context.Context
	cancel context.CancelFunc
	adapter MC.ProxyAdapter
	service *shadowaead.Service // TCP only; never call the upstream UDP NAT service.
	listener net.Listener
	packet *net.UDPConn
	codec *udpCodec
	limits bridgeLimits
	mu sync.Mutex
	closed bool
	sockets map[io.Closer]struct{}
	flows map[udpFlowKey]*udpFlow
	sourceFlows map[netip.AddrPort]int
	queuedBytes int
	slots chan struct{}
	wg sync.WaitGroup
	closeOnce sync.Once
	closeDone chan struct{}
	packetWrite sync.Mutex
}

func (b *bridge) track(c io.Closer) bool {
	b.mu.Lock()
	if b.closed { b.mu.Unlock(); _ = c.Close(); return false }
	b.sockets[c] = struct{}{}
	b.mu.Unlock()
	return true
}
func (b *bridge) untrack(c io.Closer) {
	b.mu.Lock(); delete(b.sockets, c); b.mu.Unlock()
	_ = c.Close()
}
// Add and the closed check share the same lock as close, so Wait never races
// with an Add after the final tracked goroutine exits.
func (b *bridge) spawn(fn func()) bool {
	b.mu.Lock()
	defer b.mu.Unlock()
	if b.closed { return false }
	b.wg.Add(1)
	go func() { defer b.wg.Done(); fn() }()
	return true
}
func (b *bridge) close() {
	b.closeOnce.Do(func() {
		b.mu.Lock()
		b.closed = true
		cs := make([]io.Closer, 0, len(b.sockets))
		for c := range b.sockets { cs = append(cs, c) }
		b.mu.Unlock()
		b.cancel()
		if b.listener != nil { _ = b.listener.Close() }
		if b.packet != nil { _ = b.packet.Close() }
		// Close network resources BEFORE waiting for their readers, and never
		// invoke external Close methods under the bridge/map mutex.
		for _, c := range cs { _ = c.Close() }
		if b.adapter != nil { _ = b.adapter.Close() }
		b.wg.Wait()
		close(b.closeDone)
	})
	<-b.closeDone
}

func validDestination(dst M.Socksaddr) bool {
	if dst.Port == 0 { return false }
	if dst.IsFqdn() { return validHost(dst.Fqdn) }
	return dst.Addr.IsValid() && dst.Addr.Zone() == "" && !dst.Addr.IsUnspecified() && !dst.Addr.IsMulticast()
}
func metadata(dst M.Socksaddr, udp bool) *MC.Metadata {
	m := &MC.Metadata{Type: MC.INNER, NetWork: MC.TCP, DstPort: dst.Port}
	if udp { m.NetWork = MC.UDP }
	if dst.IsFqdn() { m.Host = dst.Fqdn } else { m.DstIP = dst.Addr.Unmap() }
	return m
}
func (b *bridge) NewError(context.Context, error) {} // Never log credentials/endpoints.
func (b *bridge) NewConnection(ctx context.Context, c net.Conn, md M.Metadata) error {
	if !validDestination(md.Destination) { return errConfig }
	_ = c.SetReadDeadline(time.Time{})
	dialCtx, cancel := context.WithTimeout(ctx, b.limits.dialTimeout)
	remote, err := b.adapter.DialContext(dialCtx, metadata(md.Destination, false))
	cancel()
	if err != nil { if remote != nil { _ = remote.Close() }; return err }
	if remote == nil { return errConfig }
	if !b.track(remote) { return net.ErrClosed }
	defer b.untrack(remote)
	// This child is joined before the handler returns; stopping closes both
	// sockets. Full-close semantics are deliberate (no unbounded half-close).
	done := make(chan struct{})
	go func() { _, _ = io.Copy(remote, c); _ = remote.Close(); _ = c.Close(); close(done) }()
	_, _ = io.Copy(c, remote)
	_ = remote.Close(); _ = c.Close()
	<-done
	return nil
}
// Required by shadowsocks.Handler, but deliberately unreachable. Pinned sing
// udpnat has blocking enqueue/unowned queued buffers; use our bounded UDP path.
func (b *bridge) NewPacketConnection(_ context.Context, c N.PacketConn, _ M.Metadata) error {
	_ = c.Close()
	return errors.New("upstream UDP NAT disabled")
}
func (b *bridge) serveTCP() {
	for {
		c, err := b.listener.Accept()
		if err != nil { return }
		addr, ok := c.RemoteAddr().(*net.TCPAddr)
		if !ok || !addr.IP.IsLoopback() { _ = c.Close(); continue }
		select { case b.slots <- struct{}{}: default: _ = c.Close(); continue }
		if !b.track(c) { <-b.slots; return }
		if !b.spawn(func() {
			defer func() { <-b.slots; b.untrack(c) }()
			_ = c.SetReadDeadline(time.Now().Add(b.limits.handshakeTimeout))
			_ = b.service.NewConnection(b.ctx, c, M.Metadata{Source: M.SocksaddrFromNet(c.RemoteAddr())})
		}) { <-b.slots; b.untrack(c); return }
	}
}

func validLocalPassword(password string) bool {
	if len(password) != 64 { return false }
	for _, c := range password { if !((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')) { return false } }
	return true
}

// Owns a from entry, even on error. Does not install the process-global active
// pointer: loopback tests can construct/close isolated instances directly.
func newBridge(a MC.ProxyAdapter, password string, limits bridgeLimits) (b *bridge, port int, err error) {
	if a == nil { return nil, 0, errConfig }
	ctx, cancel := context.WithCancel(context.Background())
	b = &bridge{ctx: ctx, cancel: cancel, adapter: a, limits: limits,
		sockets: make(map[io.Closer]struct{}), flows: make(map[udpFlowKey]*udpFlow),
		sourceFlows: make(map[netip.AddrPort]int), closeDone: make(chan struct{})}
	defer func() { if err != nil { b.close() } }()
	if !validLocalPassword(password) || limits.connections < 1 || limits.udpFlows < 1 || limits.udpPerSource < 1 || limits.udpQueue < 1 || limits.queuedBytes < 1 || limits.dialTimeout <= 0 || limits.handshakeTimeout <= 0 || limits.writeTimeout <= 0 || limits.idleTimeout <= 0 {
		return b, 0, errConfig
	}
	b.slots = make(chan struct{}, limits.connections)
	b.codec, err = newUDPCodec(password)
	if err != nil { return b, 0, err }
	b.service, err = shadowaead.NewService("chacha20-ietf-poly1305", nil, password, 60, b)
	if err != nil { return b, 0, err }
	// TCP and UDP bind the same ephemeral loopback port; both require AEAD auth.
	b.listener, err = net.Listen("tcp4", "127.0.0.1:0")
	if err != nil { return b, 0, err }
	port = b.listener.Addr().(*net.TCPAddr).Port
	b.packet, err = net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1), Port: port})
	if err != nil { return b, 0, err }
	b.spawn(b.serveTCP)
	b.spawn(b.serveUDP)
	return b, port, nil
}

// Pure-Go lifecycle entrypoints used by tests and the stable C ABI.
func start(config []byte, password string) (int, error) {
	lifecycle.Lock()
	defer lifecycle.Unlock()
	if active != nil { return 0, errRunning }
	if !validLocalPassword(password) { return 0, errConfig }
	cfg, err := parseConfig(config)
	if err != nil { return 0, err }
	a, err := makeAdapter(cfg)
	if err != nil { return 0, errConfig }
	b, port, err := newBridge(a, password, defaultBridgeLimits())
	if err != nil { return 0, err }
	active = b
	return port, nil
}
func stop() {
	lifecycle.Lock()
	defer lifecycle.Unlock()
	if active != nil { active.close(); active = nil }
}
func testConfig(config []byte) error {
	c, err := parseConfig(config)
	if err != nil { return err }
	a, err := makeAdapter(c)
	if err != nil { return err }
	return a.Close()
}

//export little_protocol_start
func little_protocol_start(config *C.char, password *C.char) (ret C.int) {
	ret = -9
	defer func() { if recover() != nil { ret = -9 } }()
	if config == nil || password == nil { return -1 }
	// Bound C string scans before allocating/copying; the in-process caller
	// still owns pointer validity and must provide readable NUL-terminated data.
	n := C.strnlen(config, C.size_t(maxConfigSize+1))
	p := C.strnlen(password, 65)
	if n > maxConfigSize || p != 64 { return -3 }
	port, err := start([]byte(C.GoStringN(config, C.int(n))), C.GoStringN(password, C.int(p)))
	if err == errRunning { return -2 }
	if err != nil { return -3 }
	return C.int(port)
}

//export little_protocol_stop
func little_protocol_stop() { stop() }

//export little_protocol_test
func little_protocol_test(config *C.char) (ret C.int) {
	ret = -9
	defer func() { if recover() != nil { ret = -9 } }()
	if config == nil { return -1 }
	n := C.strnlen(config, C.size_t(maxConfigSize+1))
	if n > maxConfigSize { return -3 }
	c, err := parseConfig([]byte(C.GoStringN(config, C.int(n))))
	if err != nil { return -3 }
	a, err := makeAdapter(c)
	if err != nil { return -4 }
	_ = a.Close()
	return 0
}

// Used in tests without a DNS lookup; also avoids ever formatting a wildcard
// listen address as a client destination.
func loopbackAddress(port int) string { return net.JoinHostPort("127.0.0.1", strconv.Itoa(port)) }
func main() {}
