package main
import(
 "context"
 "net"
 "io"
 "net/http"
 "net/http/httptest"
 "net/netip"
 "testing"
 "time"
 C "github.com/metacubex/mihomo/constant"
)
// Real local TLS handshakes with a test-only untrusted certificate. No public
// node, DNS request or VPN. Setting permission alone must remain strict.
func TestLoopbackTLSRequiresRequestedOptIn(t *testing.T){
 s:=httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter,r *http.Request){_,_=io.WriteString(w,"test")}));defer s.Close()
 p:=s.Listener.Addr().(*net.TCPAddr).Port
 for _,tc:=range []struct{allow,skip,ok bool}{{false,false,false},{true,false,false},{true,true,true}}{
  m:=map[string]any{"Type":"vless","Server":"127.0.0.1","Port":p,"UUID":testUUID,"TLS":true,"SNI":"localhost","AllowInsecure":tc.allow,"SkipCertVerify":tc.skip}
  cfg,e:=parseMap(m);if e!=nil{t.Fatal(e)};a,e:=makeAdapter(cfg);if e!=nil{t.Fatal(e)}
  ctx,cancel:=context.WithTimeout(context.Background(),2*time.Second)
  c,e:=a.DialContext(ctx,&C.Metadata{NetWork:C.TCP,DstIP:netip.MustParseAddr("127.0.0.1"),DstPort:80})
  if c!=nil{_=c.SetDeadline(time.Now().Add(2*time.Second));if e==nil{_,e=c.Write([]byte("synthetic"))};_=c.Close()};cancel();_=a.Close()
  if (e==nil)!=tc.ok{t.Fatalf("allow=%v skip=%v: success=%v",tc.allow,tc.skip,e==nil)}
 }
}
