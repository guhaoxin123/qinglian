package main

import (
 "context"
 "errors"
 "net"
 "net/netip"
 "sync"
 "time"

 SS "github.com/metacubex/mihomo/transport/shadowsocks/core"
 AEAD "github.com/metacubex/mihomo/transport/shadowsocks/shadowaead"
 S "github.com/metacubex/mihomo/transport/socks5"
 M "github.com/metacubex/sing/common/metadata"
)

const maxUDPPacket = 65507
// Cipher is immutable. Only authenticated salts enter a bounded replay window.
type udpCodec struct {
 cipher AEAD.Cipher
 mu sync.Mutex
 seen map[[32]byte]bool
 ring [4096][32]byte
 next int
 count int
}
func newUDPCodec(password string) (*udpCodec,error) {
 c,err:=AEAD.Chacha20Poly1305(SS.Kdf(password,32))
 if err!=nil{return nil,err}
 return &udpCodec{cipher:c,seen:make(map[[32]byte]bool)},nil
}
func (c *udpCodec) decode(dst,packet []byte)([]byte,error){
 if len(packet)>maxUDPPacket{return nil,errConfig}
 plain,err:=AEAD.Unpack(dst,packet,c.cipher);if err!=nil{return nil,err}
 var salt [32]byte;copy(salt[:],packet[:32])
 c.mu.Lock();defer c.mu.Unlock()
 if c.seen[salt]{return nil,errors.New("replayed local packet")}
 if c.count==len(c.ring){delete(c.seen,c.ring[c.next])}else{c.count++}
 c.ring[c.next]=salt;c.seen[salt]=true;c.next=(c.next+1)%len(c.ring)
 return plain,nil
}
func (c *udpCodec) encode(dst,plain []byte)([]byte,error){
 if len(plain)+48>maxUDPPacket||len(dst)<len(plain)+48{return nil,errConfig}
 return AEAD.Pack(dst,plain,c.cipher)
}
type udpFlowKey struct { source netip.AddrPort; destination string }
type udpFlow struct { key udpFlowKey; destination M.Socksaddr; queue chan []byte; ctx context.Context; cancel context.CancelFunc }
func (b *bridge) serveUDP(){
 packet:=make([]byte,65536);plain:=make([]byte,65536)
 for {
  n,source,err:=b.packet.ReadFromUDPAddrPort(packet);if err!=nil{return}
  if !source.Addr().IsLoopback(){continue}
  decoded,err:=b.codec.decode(plain,packet[:n]);if err!=nil{continue}
  addr:=S.SplitAddr(decoded);if addr==nil{continue}
  dst:=M.ParseSocksaddr(addr.String());if !validDestination(dst){continue}
  b.enqueueUDP(source,dst,decoded[len(addr):])
 }
}
// Nonblocking enqueue; all memory/flow accounting is under one mutex. The
// socket reader never waits for a remote dial and never owns a queued buffer.
func (b *bridge) enqueueUDP(source netip.AddrPort,dst M.Socksaddr,payload []byte)bool{
 key:=udpFlowKey{source:source,destination:dst.String()}
 b.mu.Lock();defer b.mu.Unlock()
 if b.closed||len(payload)>maxUDPPacket||b.queuedBytes+len(payload)>b.limits.queuedBytes{return false}
 f:=b.flows[key]
 if f==nil{
  if len(b.flows)>=b.limits.udpFlows||b.sourceFlows[source]>=b.limits.udpPerSource{return false}
  ctx,cancel:=context.WithCancel(b.ctx)
  f=&udpFlow{key:key,destination:dst,queue:make(chan []byte,b.limits.udpQueue),ctx:ctx,cancel:cancel}
  b.flows[key]=f;b.sourceFlows[source]++;b.wg.Add(1)
  go func(){defer b.wg.Done();b.runUDP(f)}()
 }
 if f.ctx.Err()!=nil||len(f.queue)>=cap(f.queue){return false}
 data:=append([]byte(nil),payload...);b.queuedBytes+=len(data);f.queue<-data
 return true
}
func(b *bridge) removeFlow(f *udpFlow){
 f.cancel();b.mu.Lock();defer b.mu.Unlock()
 if b.flows[f.key]!=f{return}
 delete(b.flows,f.key);b.sourceFlows[f.key.source]--
 if b.sourceFlows[f.key.source]==0{delete(b.sourceFlows,f.key.source)}
 for{select{case p:=<-f.queue:b.queuedBytes-=len(p);default:return}}
}
func(b *bridge) runUDP(f *udpFlow){
 defer b.removeFlow(f)
 ctx,cancel:=context.WithTimeout(f.ctx,b.limits.dialTimeout)
 md:=metadata(f.destination,true)
 remote,err:=b.adapter.ListenPacketContext(ctx,md)
 if err==nil&&remote!=nil{err=remote.ResolveUDP(ctx,md)}
 cancel()
 if err!=nil||remote==nil{if remote!=nil{_ = remote.Close()};return}
 target:=md.UDPAddr();if target==nil{_ = remote.Close();return}
 if !b.track(remote){return}
 defer b.untrack(remote)
 done:=make(chan struct{})
 go func(){
  defer close(done);defer f.cancel()
  data:=make([]byte,65536);plain:=make([]byte,65536);encrypted:=make([]byte,65536)
  for{
   _=remote.SetReadDeadline(time.Now().Add(b.limits.idleTimeout))
   n,from,err:=remote.ReadFrom(data);if err!=nil{return}
   address:=S.ParseAddrToSocksAddr(from);if address==nil{continue}
   if !validDestination(M.ParseSocksaddr(address.String()))||len(address)+n+48>maxUDPPacket{continue}
   copy(plain,address);copy(plain[len(address):],data[:n])
   packet,err:=b.codec.encode(encrypted,plain[:len(address)+n]);if err!=nil{continue}
   b.packetWrite.Lock();_=b.packet.SetWriteDeadline(time.Now().Add(b.limits.writeTimeout));_,err=b.packet.WriteToUDPAddrPort(packet,f.key.source);b.packetWrite.Unlock()
   if err!=nil{return}
  }
 }()
 defer func(){_ = remote.Close();<-done}()
 for{
  select{
  case <-f.ctx.Done():return
  case data:=<-f.queue:
   b.mu.Lock();b.queuedBytes-=len(data);b.mu.Unlock()
   if f.ctx.Err()!=nil{return}
   _=remote.SetWriteDeadline(time.Now().Add(b.limits.writeTimeout))
   if _,err=remote.WriteTo(data,target);err!=nil{return}
  }
 }
}
