package main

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
 "github.com/metacubex/sing/common/buf"
 "github.com/metacubex/sing/common/bufio"
 M "github.com/metacubex/sing/common/metadata"
 N "github.com/metacubex/sing/common/network"
 "github.com/miekg/dns"
 "github.com/sirupsen/logrus"
)

// Android cgo resolves proxy hosts through Bionic's system resolver. No public
// controller, tun, background updates, geodata, profile fetching or files here.
type systemResolver struct{}
func (systemResolver) lookup(ctx context.Context, network, host string)([]netip.Addr,error){
 a,e:=net.DefaultResolver.LookupNetIP(ctx,network,host);if e!=nil{return nil,e}
 for i:=range a{a[i]=a[i].Unmap()};return a,nil
}
func (r systemResolver) LookupIP(c context.Context,h string)([]netip.Addr,error){return r.lookup(c,"ip",h)}
func (r systemResolver) LookupIPv4(c context.Context,h string)([]netip.Addr,error){return r.lookup(c,"ip4",h)}
func (r systemResolver) LookupIPv6(c context.Context,h string)([]netip.Addr,error){return r.lookup(c,"ip6",h)}
func (systemResolver) ResolveECH(context.Context,string)([]byte,error){return nil,errors.New("ECH disabled")}
func (systemResolver) ExchangeContext(context.Context,*dns.Msg)(*dns.Msg,error){return nil,errors.New("raw DNS disabled")}
func (systemResolver) Invalid()bool{return true}
func (systemResolver) ClearCache(){}
func (systemResolver) ResetConnection(){}
func init(){resolver.SystemResolver=systemResolver{};resolver.DisableIPv6=true;logrus.SetOutput(io.Discard)}

var lifecycle sync.Mutex
var active *bridge

type bridge struct {
 ctx context.Context
 cancel context.CancelFunc
 adapter MC.ProxyAdapter
 service *shadowaead.Service
 listener net.Listener
 packet net.PacketConn
 mu sync.Mutex
 closed bool
 sockets map[io.Closer]struct{}
 slots chan struct{}
}
func (b *bridge) track(c io.Closer)bool{
 b.mu.Lock();defer b.mu.Unlock();if b.closed{_ = c.Close();return false};b.sockets[c]=struct{}{};return true
}
func (b *bridge) untrack(c io.Closer){b.mu.Lock();delete(b.sockets,c);b.mu.Unlock();_ = c.Close()}
func (b *bridge) close(){
 b.cancel();b.mu.Lock();if b.closed{b.mu.Unlock();return};b.closed=true
 cs:=make([]io.Closer,0,len(b.sockets));for c:=range b.sockets{cs=append(cs,c)};b.mu.Unlock()
 if b.listener!=nil{_ = b.listener.Close()};if b.packet!=nil{_ = b.packet.Close()}
 for _,c:=range cs{_ = c.Close()};_ = b.adapter.Close()
}
func metadata(dst M.Socksaddr,udp bool)*MC.Metadata{
 m:=&MC.Metadata{Type:MC.INNER,NetWork:MC.TCP,DstPort:dst.Port}
 if udp{m.NetWork=MC.UDP};if dst.IsFqdn(){m.Host=dst.Fqdn}else{m.DstIP=dst.Addr.Unmap()};return m
}
func(b *bridge)NewError(context.Context,error){} // never log credentials/endpoints
func(b *bridge)NewConnection(ctx context.Context,c net.Conn,md M.Metadata)error{
 _ = c.SetReadDeadline(time.Time{})
 dialCtx,cancel:=context.WithTimeout(ctx,15*time.Second)
 remote,e:=b.adapter.DialContext(dialCtx,metadata(md.Destination,false));cancel();if e!=nil{return e}
 if !b.track(remote){return net.ErrClosed};defer b.untrack(remote)
 done:=make(chan struct{},1)
 go func(){_,_ = io.Copy(remote,c);_ = remote.Close();_ = c.Close();done<-struct{}{}}()
 _,_ = io.Copy(c,remote);_ = remote.Close();_ = c.Close();<-done
 return nil
}
// One upstream packet connection per destination: VLESS UDP-over-stream is
// destination-bound, while a local SS UDP association can carry many targets.
type udpFlow struct{conn MC.PacketConn; addr *net.UDPAddr}
func(b *bridge)NewPacketConnection(ctx context.Context,c N.PacketConn,md M.Metadata)error{
 select{case b.slots<-struct{}{}:defer func(){<-b.slots}();default:_=c.Close();return errors.New("flow limit")}
 if !b.track(c){return net.ErrClosed};defer b.untrack(c)
 flows:=map[string]*udpFlow{};var writes sync.Mutex
 defer func(){for _,f:=range flows{b.untrack(f.conn)}}()
 for{
  data:=buf.NewPacket();dst,e:=c.ReadPacket(data);if e!=nil{data.Release();return e}
  key:=dst.String();f:=flows[key]
  if f==nil{
   if len(flows)>=64{data.Release();continue}
   m:=metadata(dst,true);dialCtx,cancel:=context.WithTimeout(ctx,15*time.Second)
   pc,err:=b.adapter.ListenPacketContext(dialCtx,m)
   if err==nil{err=pc.ResolveUDP(dialCtx,m)};cancel()
   if err!=nil{if pc!=nil{_=pc.Close()};data.Release();continue}
   if !b.track(pc){data.Release();return net.ErrClosed}
   f=&udpFlow{conn:pc,addr:m.UDPAddr()};flows[key]=f
   go func(pc MC.PacketConn){
    rw:=N.NewReadWaitOptions(nil,c)
    for{
     packet:=rw.NewPacketBuffer();_ = pc.SetReadDeadline(time.Now().Add(60*time.Second))
     n,from,err:=pc.ReadFrom(packet.FreeBytes());if err!=nil{packet.Release();return}
     packet.Truncate(n);rw.PostReturn(packet)
     writes.Lock();err=c.WritePacket(packet,M.SocksaddrFromNet(from));writes.Unlock()
     if err!=nil{packet.Release();return}
    }
   }(pc)
  }
  _ = f.conn.SetWriteDeadline(time.Now().Add(15*time.Second));_,e=f.conn.WriteTo(data.Bytes(),f.addr);data.Release()
  if e!=nil{return e}
 }
}
func(b *bridge)serveTCP(){
 for{c,e:=b.listener.Accept();if e!=nil{return}
  select{case b.slots<-struct{}{}:default:_=c.Close();continue}
  if !b.track(c){<-b.slots;return}
  go func(){defer func(){<-b.slots;b.untrack(c)}();_ = c.SetReadDeadline(time.Now().Add(10*time.Second));_ = b.service.NewConnection(b.ctx,c,M.Metadata{Source:M.SocksaddrFromNet(c.RemoteAddr())})}()
 }
}
func(b *bridge)serveUDP(){
 c:=bufio.NewPacketConn(b.packet);rw:=N.NewReadWaitOptions(c,b.service)
 for{packet:=rw.NewPacketBuffer();src,e:=c.ReadPacket(packet);if e!=nil{packet.Release();return};rw.PostReturn(packet)
  if !src.Addr.IsLoopback(){packet.Release();continue}
  if e=b.service.NewPacket(b.ctx,c,packet,M.Metadata{Source:src});e!=nil{packet.Release()}
 }
}
func start(config []byte,password string)(int,error){
 if len(password)!=64{return 0,errConfig};for _,c:=range password{if !((c>='0'&&c<='9')||(c>='a'&&c<='f')){return 0,errConfig}}
 cfg,e:=parseConfig(config);if e!=nil{return 0,e};a,e:=makeAdapter(cfg);if e!=nil{return 0,errConfig}
 ctx,cancel:=context.WithCancel(context.Background())
 b:=&bridge{ctx:ctx,cancel:cancel,adapter:a,sockets:make(map[io.Closer]struct{}),slots:make(chan struct{},256)}
 b.service,e=shadowaead.NewService("chacha20-ietf-poly1305",nil,password,60,b)
 if e!=nil{b.close();return 0,e}
 // TCP and UDP bind the same ephemeral loopback port; both require AEAD auth.
 b.listener,e=net.Listen("tcp4","127.0.0.1:0");if e!=nil{b.close();return 0,e}
 port:=b.listener.Addr().(*net.TCPAddr).Port
 b.packet,e=net.ListenPacket("udp4",net.JoinHostPort("127.0.0.1",strconv.Itoa(port)))
 if e!=nil{b.close();return 0,e};active=b;go b.serveTCP();go b.serveUDP();return port,nil
}
//export little_protocol_start
func little_protocol_start(config *C.char,password *C.char)(ret C.int){
 ret=-9;defer func(){if recover()!=nil{ret=-9}}();lifecycle.Lock();defer lifecycle.Unlock()
 if config==nil||password==nil{return -1};if active!=nil{return -2}
 port,e:=start([]byte(C.GoString(config)),C.GoString(password));if e!=nil{return -3};return C.int(port)
}
//export little_protocol_stop
func little_protocol_stop(){lifecycle.Lock();defer lifecycle.Unlock();if active!=nil{active.close();active=nil}}
//export little_protocol_test
func little_protocol_test(config *C.char)(ret C.int){
 ret=-9;defer func(){if recover()!=nil{ret=-9}}();if config==nil{return -1}
 c,e:=parseConfig([]byte(C.GoString(config)));if e!=nil{return -3};a,e:=makeAdapter(c);if e!=nil{return -4};_ = a.Close();return 0
}
func main(){}
