package main
import (
 "bytes"
 "context"
 "io"
 "net"
 "net/netip"
 "sync/atomic"
 "testing"
 "time"
 C "github.com/metacubex/mihomo/constant"
 O "github.com/metacubex/mihomo/littleoutbound"
 SS "github.com/metacubex/mihomo/transport/shadowsocks/core"
 S "github.com/metacubex/mihomo/transport/socks5"
 M "github.com/metacubex/sing/common/metadata"
)
type loopAdapter struct { *O.Base; calls atomic.Int32; block bool }
func fakeAdapter()*loopAdapter{return &loopAdapter{Base:O.NewBase(O.BaseOption{Name:"loopback-test",UDP:true})}}
func (a *loopAdapter) DialContext(ctx context.Context,md *C.Metadata)(C.Conn,error){
 a.calls.Add(1);if a.block{<-ctx.Done();return nil,ctx.Err()}
 if !md.DstIP.IsLoopback(){return nil,errConfig}
 c,err:=(&net.Dialer{}).DialContext(ctx,"tcp4",net.JoinHostPort(md.DstIP.String(),portString(md.DstPort)));if err!=nil{return nil,err};return O.NewConn(c,a),nil
}
func (a *loopAdapter) ListenPacketContext(ctx context.Context,md *C.Metadata)(C.PacketConn,error){
 a.calls.Add(1);if a.block{<-ctx.Done();return nil,ctx.Err()}
 if !md.DstIP.IsLoopback(){return nil,errConfig}
 p,e:=net.ListenPacket("udp4","127.0.0.1:0");if e!=nil{return nil,e};return O.NewPacketConn(p,a),nil
}
func portString(p uint16)string{return netip.AddrPortFrom(netip.MustParseAddr("127.0.0.1"),p).String()[10:]}
func closeWithin(t *testing.T,b *bridge){t.Helper();done:=make(chan struct{});go func(){b.close();close(done)}();select{case <-done:case <-time.After(3*time.Second):t.Fatal("bridge stop stuck")}}
func TestLoopbackTCP(t *testing.T){
 listener,e:=net.Listen("tcp4","127.0.0.1:0");if e!=nil{t.Fatal(e)};defer listener.Close()
 server:=make(chan struct{});go func(){defer close(server);c,e:=listener.Accept();if e!=nil{return};defer c.Close();_=c.SetDeadline(time.Now().Add(3*time.Second));_,_=io.Copy(c,c)}()
 a:=fakeAdapter();b,port,e:=newBridge(a,testPassword,defaultBridgeLimits());if e!=nil{t.Fatal(e)};defer closeWithin(t,b)
 raw,e:=net.Dial("tcp4",loopbackAddress(port));if e!=nil{t.Fatal(e)}
 cipher,e:=SS.PickCipher("chacha20-ietf-poly1305",nil,testPassword);if e!=nil{t.Fatal(e)};c:=cipher.StreamConn(raw);defer c.Close();_=c.SetDeadline(time.Now().Add(3*time.Second))
 payload:=[]byte("synthetic TCP payload");data:=append([]byte(S.ParseAddr(listener.Addr().String())),payload...)
 if _,e=c.Write(data);e!=nil{t.Fatal(e)};got:=make([]byte,len(payload));if _,e=io.ReadFull(c,got);e!=nil{t.Fatal(e)};if !bytes.Equal(payload,got){t.Fatal("TCP payload corrupted")}
 _=c.Close();<-server;if a.calls.Load()!=1{t.Fatal("unexpected remote calls")}
}
func TestLoopbackUDPAuthenticationReplay(t *testing.T){
 target,e:=net.ListenUDP("udp4",&net.UDPAddr{IP:net.IPv4(127,0,0,1)});if e!=nil{t.Fatal(e)};defer target.Close()
 go func(){data:=make([]byte,65536);for{n,from,e:=target.ReadFromUDP(data);if e!=nil{return};_,_=target.WriteToUDP(data[:n],from)}}()
 a:=fakeAdapter();b,port,e:=newBridge(a,testPassword,defaultBridgeLimits());if e!=nil{t.Fatal(e)};defer closeWithin(t,b)
 c,e:=net.DialUDP("udp4",nil,&net.UDPAddr{IP:net.IPv4(127,0,0,1),Port:port});if e!=nil{t.Fatal(e)};defer c.Close()
 client,_:=newUDPCodec(testPassword);wrong,_:=newUDPCodec("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa")
 plain:=append([]byte(S.ParseAddr(target.LocalAddr().String())),[]byte("UDP payload")...)
 bad,_:=wrong.encode(make([]byte,65536),plain);_,_=c.Write(bad);_=c.SetReadDeadline(time.Now().Add(80*time.Millisecond));buf:=make([]byte,65536);if _,e=c.Read(buf);e==nil{t.Fatal("unauthenticated packet answered")};if a.calls.Load()!=0{t.Fatal("unauthenticated packet allocated outbound")}
 packet,_:=client.encode(make([]byte,65536),plain);_,_=c.Write(packet);_=c.SetReadDeadline(time.Now().Add(3*time.Second));n,e:=c.Read(buf);if e!=nil{t.Fatal(e)};decoded,e:=client.decode(make([]byte,65536),buf[:n]);if e!=nil{t.Fatal(e)};if !bytes.Equal(decoded,plain){t.Fatal("UDP address/payload corrupted")}
 _,_=c.Write(packet);_=c.SetReadDeadline(time.Now().Add(80*time.Millisecond));if _,e=c.Read(buf);e==nil{t.Fatal("replay accepted")}
 closeWithin(t,b);b.mu.Lock();defer b.mu.Unlock();if len(b.flows)!=0||b.queuedBytes!=0{t.Fatal("flow memory leaked")}
}
func TestLimitsCancellationAndRestart(t *testing.T){
 a:=fakeAdapter();a.block=true;limits:=defaultBridgeLimits();limits.udpFlows=2;limits.udpPerSource=1;limits.udpQueue=2;limits.queuedBytes=16
 b,_,e:=newBridge(a,testPassword,limits);if e!=nil{t.Fatal(e)}
 source:=netip.MustParseAddrPort("127.0.0.1:1111");dst:=M.ParseSocksaddr("127.0.0.1:2222")
 if !b.enqueueUDP(source,dst,make([]byte,8))||!b.enqueueUDP(source,dst,make([]byte,8)){t.Fatal("normal enqueue failed")}
 if b.enqueueUDP(source,dst,make([]byte,8)){t.Fatal("queue cap ignored")}
 if b.enqueueUDP(source,M.ParseSocksaddr("127.0.0.1:2223"),nil){t.Fatal("per-source cap ignored")}
 closeWithin(t,b);if b.enqueueUDP(source,dst,nil){t.Fatal("enqueue after close")}
 b.mu.Lock();if b.queuedBytes!=0||len(b.flows)!=0{t.Error("cancellation leaked memory")};b.mu.Unlock()
 raw:=[]byte("{\"Type\":\"vless\",\"Server\":\"127.0.0.1\",\"Port\":443,\"UUID\":\""+testUUID+"\"}")
 for i:=0;i<3;i++{if _,e=start(raw,testPassword);e!=nil{t.Fatal(e)};if _,e=start(raw,testPassword);e!=errRunning{t.Fatal("double start accepted")};stop();stop()}
}
