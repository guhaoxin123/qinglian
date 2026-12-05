package main

import (
	"bytes"
	"encoding/base64"
	"encoding/json"
	"errors"
	"io"
	"net"
	"net/textproto"
	"net/url"
	"reflect"
	"regexp"
	"strconv"
	"strings"
	"unicode/utf8"

	C "github.com/metacubex/mihomo/constant"
	O "github.com/metacubex/mihomo/littleoutbound"
)

// Private, exact-key interface. AllowInsecure is an APP-OWNED policy bit, not a
// subscription/node option. The Java caller must populate it from the explicit
// local setting (default false), never from imported JSON or a share URL.
// Authorization alone never turns off verification: a node must also request
// SkipCertVerify, or TUIC DisableSNI (which upstream implements as a TLS bypass).
// The C ABI is trusted in-process; this is not authentication of its caller.
type Config struct {
	Type string
	Server string
	Port int
	UUID string
	Password string
	Encryption string
	Flow string
	Network string
	TLS bool
	SNI string
	ClientFingerprint string
	ALPN []string
	WSPath string
	WSHeaders map[string]string
	GRPCServiceName string
	H2Host []string
	H2Path string
	UDPRelayMode string
	CongestionController string
	ReduceRTT bool
	AllowInsecure bool
	DisableSNI bool
	SkipCertVerify bool
	Obfs string
	ObfsPassword string
	Up string
	Down string
}

const maxConfigSize = 32768

var uuidPattern = regexp.MustCompile("^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$")
var hostLabelPattern = regexp.MustCompile("^[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?$")
var headerPattern = regexp.MustCompile("^[A-Za-z0-9!#$%&'*+.^_`|~-]+$")
var grpcPattern = regexp.MustCompile("^[A-Za-z0-9._~/-]*$")
var errConfig = errors.New("invalid or unsupported protocol configuration")
var errTLS = errors.New("TLS verification bypass requires explicit app authorization")

func validHost(s string) bool {
	if len(s) == 0 || len(s) > 253 { return false }
	if net.ParseIP(s) != nil { return true }
	for _, label := range strings.Split(s, ".") {
		if len(label) > 63 || !hostLabelPattern.MatchString(label) { return false }
	}
	return true
}

func member(s string, values ...string) bool {
	for _, v := range values { if s == v { return true } }
	return false
}

func clean(s string) bool {
	if !utf8.ValidString(s) { return false }
	for _, r := range s {
		// Reject replacement runes too: encoding/json silently replaces malformed
		// Unicode surrogate escapes; do not silently change a credential.
		if r < 0x20 || r == 0x7f || r == utf8.RuneError { return false }
	}
	return true
}

func validPath(s string) bool {
	if s == "" { return true }
	if len(s) > 2048 || !strings.HasPrefix(s, "/") || strings.HasPrefix(s, "//") || !clean(s) || strings.ContainsAny(s, " #\\") { return false }
	u, err := url.ParseRequestURI(s)
	return err == nil && u.Host == "" && u.Scheme == "" && u.Fragment == "" && clean(u.Path) && !strings.HasPrefix(u.Path, "//")
}

// An HTTP authority, not an arbitrary URL, userinfo, or header fragment.
func authorityHost(s string) (string, bool) {
	if validHost(s) { return s, true }
	if strings.HasPrefix(s, "[") && strings.HasSuffix(s, "]") {
		h := s[1:len(s)-1]
		return h, net.ParseIP(h) != nil
	}
	h, p, err := net.SplitHostPort(s)
	if err != nil || !validHost(h) || p == "" { return "", false }
	for _, c := range p { if c < '0' || c > '9' { return "", false } }
	n, err := strconv.Atoi(p)
	return h, err == nil && n >= 1 && n <= 65535
}

// Decode tokens first: encoding/json otherwise accepts case-folded struct keys,
// duplicates, and null for scalar values. Reject all three, including escaped
// duplicate keys. WSHeaders additionally requires case-insensitive uniqueness.
func uniqueJSON(d *json.Decoder, depth int) error {
	if depth > 8 { return errConfig }
	t, err := d.Token()
	if err != nil || t == nil { return errConfig }
	if s, ok := t.(string); ok && !clean(s) { return errConfig }
	if delim, ok := t.(json.Delim); ok {
		switch delim {
		case '{':
			seen := map[string]bool{}
			for d.More() {
				t, err = d.Token()
				if err != nil { return errConfig }
				k, ok := t.(string)
				if !ok || !clean(k) || seen[k] { return errConfig }
				seen[k] = true
				if depth == 0 {
					if _, ok := reflect.TypeOf(Config{}).FieldByName(k); !ok { return errConfig }
				}
				if err := uniqueJSON(d, depth+1); err != nil { return err }
			}
			t, err = d.Token()
			if err != nil || t != json.Delim('}') { return errConfig }
		case '[':
			for d.More() { if err := uniqueJSON(d, depth+1); err != nil { return err } }
			t, err = d.Token()
			if err != nil || t != json.Delim(']') { return errConfig }
		default:
			return errConfig
		}
	}
	return nil
}

func parseConfig(b []byte) (*Config, error) {
	if len(b) == 0 || len(b) > maxConfigSize || !utf8.Valid(b) { return nil, errConfig }
	b = bytes.TrimSpace(b)
	if len(b) == 0 || b[0] != '{' { return nil, errConfig }
	scan := json.NewDecoder(bytes.NewReader(b))
	if uniqueJSON(scan, 0) != nil { return nil, errConfig }
	d := json.NewDecoder(bytes.NewReader(b))
	d.DisallowUnknownFields()
	var c Config
	if d.Decode(&c) != nil { return nil, errConfig }
	var rest any
	if d.Decode(&rest) != io.EOF { return nil, errConfig }
	var fields map[string]json.RawMessage
	if json.Unmarshal(b, &fields) != nil { return nil, errConfig }
	if (c.Type == "tuic" || c.Type == "hysteria2") && fields["TLS"] != nil && !c.TLS {
		// QUIC is always TLS; explicitly requesting plaintext cannot be honored.
		return nil, errConfig
	}
	if err := validateConfig(&c); err != nil { return nil, err }
	return &c, nil
}

func validateConfig(c *Config) error {
	if !validHost(c.Server) || c.Port < 1 || c.Port > 65535 || (c.SNI != "" && !validHost(c.SNI)) { return errConfig }
	if (c.SkipCertVerify || c.DisableSNI) && !c.AllowInsecure { return errTLS }
	if c.DisableSNI && c.Type != "tuic" { return errConfig }
	if len(c.Password) > 4096 || !clean(c.Password) || len(c.ObfsPassword) > 4096 || !clean(c.ObfsPassword) { return errConfig }
	if len(c.ALPN) > 8 { return errConfig }
	seenALPN := map[string]bool{}
	for _, s := range c.ALPN {
		if len(s) == 0 || len(s) > 255 || seenALPN[s] { return errConfig }
		for _, r := range s { if r < 0x21 || r > 0x7e { return errConfig } }
		seenALPN[s] = true
	}
	// [] must not suppress upstream defaults (notably TUIC's h3).
	if len(c.ALPN) == 0 { c.ALPN = nil }
	if !member(c.ClientFingerprint, "", "none", "chrome", "firefox", "safari", "ios", "android", "edge", "360", "qq", "random", "randomized", "chrome120", "firefox120", "safari16") { return errConfig }
	switch c.Type {
	case "vless":
		if !uuidPattern.MatchString(c.UUID) || !member(c.Network, "", "tcp", "ws", "grpc", "h2") || !member(c.Flow, "", "xtls-rprx-vision") { return errConfig }
		if c.Flow != "" && (!c.TLS || !member(c.Network, "", "tcp")) { return errConfig }
		if !c.TLS && (c.SNI != "" || len(c.ALPN) > 0 || c.ClientFingerprint != "" || c.SkipCertVerify) { return errConfig }
		if c.Encryption != "" && c.Encryption != "none" {
			p := strings.Split(c.Encryption, ".")
			if len(p) != 4 || p[0] != "mlkem768x25519plus" || !member(p[1], "native", "xorpub", "random") || !member(p[2], "0rtt", "1rtt") { return errConfig }
			key, err := base64.RawURLEncoding.Strict().DecodeString(p[3])
			if err != nil || (len(key) != 32 && len(key) != 1184) { return errConfig }
		}
		if !validPath(c.WSPath) || !validPath(c.H2Path) || len(c.GRPCServiceName) > 1024 || !grpcPattern.MatchString(c.GRPCServiceName) { return errConfig }
		if c.Network != "ws" && (c.WSPath != "" || len(c.WSHeaders) > 0) { return errConfig }
		if c.Network != "grpc" && c.GRPCServiceName != "" { return errConfig }
		if c.Network != "h2" && (c.H2Path != "" || len(c.H2Host) > 0) { return errConfig }
		if len(c.WSHeaders) > 16 { return errConfig }
		headers := make(map[string]string, len(c.WSHeaders))
		for k, v := range c.WSHeaders {
			if len(k) > 128 || !headerPattern.MatchString(k) || !clean(v) || len(v) > 2048 { return errConfig }
			k = textproto.CanonicalMIMEHeaderKey(k)
			if _, exists := headers[k]; exists { return errConfig }
			if member(k, "Connection", "Upgrade", "Content-Length", "Transfer-Encoding", "Trailer", "Te", "Keep-Alive", "Proxy-Connection") || strings.HasPrefix(strings.ToLower(k), "sec-websocket-") { return errConfig }
			if k == "Host" { if _, ok := authorityHost(v); !ok { return errConfig } }
			headers[k] = v
		}
		c.WSHeaders = headers
		if len(c.H2Host) > 8 { return errConfig }
		for _, v := range c.H2Host { if _, ok := authorityHost(v); !ok { return errConfig } }
		// These transports hard-code ALPN upstream. Reject options that would
		// otherwise be silently ignored rather than pretend they were honored.
		if c.Network == "ws" {
			if len(c.ALPN) > 0 && (len(c.ALPN) != 1 || c.ALPN[0] != "http/1.1") { return errConfig }
			if c.WSPath != "" {
				u, _ := url.ParseRequestURI(c.WSPath)
				q, err := url.ParseQuery(u.RawQuery)
				if err != nil { return errConfig }
				if _, found := q["ed"]; found { return errConfig } // hidden early-data option upstream
			}
			if c.TLS && c.SNI == "" && headers["Host"] != "" {
				c.SNI, _ = authorityHost(headers["Host"]) // strip the authority port for certificate checking
			}
		}
		if member(c.Network, "grpc", "h2") && len(c.ALPN) > 0 && (len(c.ALPN) != 1 || c.ALPN[0] != "h2") { return errConfig }
		if c.Network == "h2" {
			if strings.Contains(c.H2Path, "?") { return errConfig }
			if len(c.H2Host) == 0 { c.H2Host = []string{c.Server} }
			if c.H2Path == "" { c.H2Path = "/" }
		}
		if c.Password != "" || c.UDPRelayMode != "" || c.CongestionController != "" || c.ReduceRTT || c.Obfs != "" || c.ObfsPassword != "" || c.Up != "" || c.Down != "" { return errConfig }
	case "tuic", "hysteria2":
		c.TLS = true
		if c.Password == "" || c.Encryption != "" || c.Flow != "" || c.Network != "" || c.ClientFingerprint != "" || c.WSPath != "" || len(c.WSHeaders) > 0 || c.GRPCServiceName != "" || c.H2Path != "" || len(c.H2Host) > 0 { return errConfig }
		if c.Type == "tuic" {
			if !uuidPattern.MatchString(c.UUID) || !member(c.UDPRelayMode, "", "native", "quic") || !member(c.CongestionController, "", "bbr", "cubic", "new_reno") || c.Obfs != "" || c.ObfsPassword != "" || c.Up != "" || c.Down != "" { return errConfig }
		} else {
			if c.Up != "" || c.Down != "" || c.UUID != "" || c.UDPRelayMode != "" || c.CongestionController != "" || c.ReduceRTT || !member(c.Obfs, "", "salamander") || (c.Obfs == "" && c.ObfsPassword != "") || (c.Obfs != "" && c.ObfsPassword == "") { return errConfig }
			// Hysteria2 uses HTTP/3. TUIC, in contrast, permits custom ALPN.
			if len(c.ALPN) > 0 && (len(c.ALPN) != 1 || c.ALPN[0] != "h3") { return errConfig }
		}
	default:
		return errConfig
	}
	return nil
}

func makeAdapter(config *Config) (C.ProxyAdapter, error) {
	if config == nil { return nil, errConfig }
	// Validate again at the constructor boundary, even for non-JSON callers.
	c := *config
	c.ALPN = append([]string(nil), config.ALPN...)
	c.H2Host = append([]string(nil), config.H2Host...)
	if err := validateConfig(&c); err != nil { return nil, err }
	switch c.Type {
	case "vless":
		return O.NewVless(O.VlessOption{Name: "little", Server: c.Server, Port: c.Port, UUID: c.UUID, Encryption: c.Encryption, Flow: c.Flow, Network: c.Network, TLS: c.TLS, UDP: true, ServerName: c.SNI, ALPN: c.ALPN, ClientFingerprint: c.ClientFingerprint, SkipCertVerify: c.SkipCertVerify, WSOpts: O.WSOptions{Path: c.WSPath, Headers: c.WSHeaders}, GrpcOpts: O.GrpcOptions{GrpcServiceName: c.GRPCServiceName}, HTTP2Opts: O.HTTP2Options{Host: c.H2Host, Path: c.H2Path}})
	case "tuic":
		return O.NewTuic(O.TuicOption{Name: "little", Server: c.Server, Port: c.Port, UUID: c.UUID, Password: c.Password, SNI: c.SNI, ALPN: c.ALPN, UdpRelayMode: c.UDPRelayMode, CongestionController: c.CongestionController, ReduceRtt: c.ReduceRTT, SkipCertVerify: c.SkipCertVerify, DisableSni: c.DisableSNI})
	case "hysteria2":
		return O.NewHysteria2(O.Hysteria2Option{Name: "little", Server: c.Server, Port: c.Port, Password: c.Password, SNI: c.SNI, ALPN: c.ALPN, Obfs: c.Obfs, ObfsPassword: c.ObfsPassword, Up: c.Up, Down: c.Down, SkipCertVerify: c.SkipCertVerify})
	}
	return nil, errConfig
}
