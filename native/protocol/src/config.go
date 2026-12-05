package main

import (
 "bytes"
 "encoding/base64"
 "encoding/json"
 "errors"
 "io"
 "net"
 "regexp"
 "strings"
 C "github.com/metacubex/mihomo/constant"
 O "github.com/metacubex/mihomo/littleoutbound"
)

// Private versioned interface: no routing, paths, external controller or plugins.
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
 DisableSNI bool
 SkipCertVerify bool
 Obfs string
 ObfsPassword string
 Up string
 Down string
}
var uuidPattern = regexp.MustCompile("^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$")
var hostPattern = regexp.MustCompile("^[A-Za-z0-9.-]+$")
var headerPattern = regexp.MustCompile("^[A-Za-z0-9!#$%&'*+.^_~-]+$")
var errConfig = errors.New("invalid or unsupported protocol configuration")
var errTLS = errors.New("certificate verification cannot be disabled")
func validHost(s string) bool {
 if len(s)==0 || len(s)>253 {return false}
 if net.ParseIP(s)!=nil {return true}
 return hostPattern.MatchString(s) && !strings.HasPrefix(s,".") && !strings.HasSuffix(s,".") && !strings.Contains(s,"..")
}
func member(s string, a ...string) bool {for _, v:=range a {if s==v{return true}};return false}
func clean(s string) bool {return !strings.ContainsAny(s,"\x00\r\n")}
func validPath(s string) bool {return s=="" || (len(s)<=2048 && strings.HasPrefix(s,"/") && !strings.HasPrefix(s,"//") && !strings.ContainsAny(s,"\x00\r\n #"))}
func parseConfig(b []byte) (*Config,error) {
 if len(b)==0 || len(b)>32768 {return nil,errConfig}
 d:=json.NewDecoder(bytes.NewReader(b));d.DisallowUnknownFields()
 var c Config
 if d.Decode(&c)!=nil {return nil,errConfig}
 var rest any;if d.Decode(&rest)!=io.EOF{return nil,errConfig}
 if !validHost(c.Server) || c.Port<1 || c.Port>65535 || (c.SNI!=""&&!validHost(c.SNI)) {return nil,errConfig}
 if c.SkipCertVerify || c.DisableSNI {return nil,errTLS}
 if len(c.Password)>4096 || !clean(c.Password) {return nil,errConfig}
 if len(c.ALPN)>8{return nil,errConfig};for _,s:=range c.ALPN{if len(s)==0||len(s)>255||!clean(s){return nil,errConfig}}
 if !member(c.ClientFingerprint,"","none","chrome","firefox","safari","ios","android","edge","360","qq","random","randomized","chrome120","firefox120","safari16"){return nil,errConfig}
 switch c.Type {
 case "vless":
  if !uuidPattern.MatchString(c.UUID) || !member(c.Network,"","tcp","ws","grpc","h2") || !member(c.Flow,"","xtls-rprx-vision"){return nil,errConfig}
  if c.Flow!="" && (!c.TLS || !member(c.Network,"","tcp")){return nil,errConfig}
  if !c.TLS && (c.SNI!=""||len(c.ALPN)>0||c.ClientFingerprint!=""){return nil,errConfig}
  if c.Encryption!="" && c.Encryption!="none" {
   p:=strings.Split(c.Encryption,".")
   if len(p)!=4 || p[0]!="mlkem768x25519plus" || !member(p[1],"native","xorpub","random") || !member(p[2],"0rtt","1rtt"){return nil,errConfig}
   key,e:=base64.RawURLEncoding.DecodeString(p[3]);if e!=nil||(len(key)!=32&&len(key)!=1184){return nil,errConfig}
  }
  if !validPath(c.WSPath)||!validPath(c.H2Path)||len(c.GRPCServiceName)>1024||!clean(c.GRPCServiceName){return nil,errConfig}
  if c.Network!="ws"&&(c.WSPath!=""||len(c.WSHeaders)>0){return nil,errConfig}
  if c.Network!="grpc"&&c.GRPCServiceName!=""{return nil,errConfig}
  if c.Network!="h2"&&(c.H2Path!=""||len(c.H2Host)>0){return nil,errConfig}
  if len(c.WSHeaders)>16{return nil,errConfig}
  for k,v:=range c.WSHeaders{if !headerPattern.MatchString(k)||!clean(v)||len(v)>2048{return nil,errConfig}}
  for _,v:=range c.H2Host{if !validHost(v){return nil,errConfig}}
  if c.Password!=""||c.UDPRelayMode!=""||c.CongestionController!=""||c.ReduceRTT||c.Obfs!=""||c.ObfsPassword!=""||c.Up!=""||c.Down!=""{return nil,errConfig}
 case "tuic","hysteria2":
  if c.Password==""||c.Encryption!=""||c.Flow!=""||c.Network!=""||c.ClientFingerprint!=""||c.WSPath!=""||len(c.WSHeaders)>0||c.GRPCServiceName!=""||c.H2Path!=""||len(c.H2Host)>0{return nil,errConfig}
  if c.Type=="tuic" {
   if !uuidPattern.MatchString(c.UUID)||!member(c.UDPRelayMode,"","native","quic")||!member(c.CongestionController,"","bbr","cubic","new_reno")||c.Obfs!=""||c.ObfsPassword!=""||c.Up!=""||c.Down!=""{return nil,errConfig}
  } else {
   if c.UUID!=""||c.UDPRelayMode!=""||c.CongestionController!=""||c.ReduceRTT||!member(c.Obfs,"","salamander")||(c.Obfs==""&&c.ObfsPassword!="")||(c.Obfs!=""&&c.ObfsPassword==""){return nil,errConfig}
  }
 default:return nil,errConfig
 }
 return &c,nil
}
func makeAdapter(c *Config)(C.ProxyAdapter,error){
 switch c.Type {
 case "vless":return O.NewVless(O.VlessOption{Name:"little",Server:c.Server,Port:c.Port,UUID:c.UUID,Encryption:c.Encryption,Flow:c.Flow,Network:c.Network,TLS:c.TLS,UDP:true,ServerName:c.SNI,ALPN:c.ALPN,ClientFingerprint:c.ClientFingerprint,WSOpts:O.WSOptions{Path:c.WSPath,Headers:c.WSHeaders},GrpcOpts:O.GrpcOptions{GrpcServiceName:c.GRPCServiceName},HTTP2Opts:O.HTTP2Options{Host:c.H2Host,Path:c.H2Path}})
 case "tuic":return O.NewTuic(O.TuicOption{Name:"little",Server:c.Server,Port:c.Port,UUID:c.UUID,Password:c.Password,SNI:c.SNI,ALPN:c.ALPN,UdpRelayMode:c.UDPRelayMode,CongestionController:c.CongestionController,ReduceRtt:c.ReduceRTT})
 case "hysteria2":return O.NewHysteria2(O.Hysteria2Option{Name:"little",Server:c.Server,Port:c.Port,Password:c.Password,SNI:c.SNI,ALPN:c.ALPN,Obfs:c.Obfs,ObfsPassword:c.ObfsPassword,Up:c.Up,Down:c.Down})
 }
 return nil,errConfig
}
