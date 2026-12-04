#![allow(dead_code)]
#[path = "../../overrides/stream.rs"] mod stream;
#[path = "../../overrides/datagram.rs"] mod datagram;
#[cfg(test)] mod tests {
use super::*;
use tokio::io::{AsyncRead, AsyncWrite, AsyncReadExt, AsyncWriteExt, ReadBuf};
use std::{io, pin::Pin, task::{Context,Poll}};
const UUID: [u8;16] = [0x12;16];
#[test] fn tcp_header_has_no_flow() {
    let h=stream::build_vless_tcp_header(&UUID,"example.org",443,2).unwrap();
    assert_eq!(h[0],0); assert_eq!(&h[1..17],&UUID); assert_eq!(&h[17..23],&[0,1,1,187,2,11]);
    assert_eq!(&h[23..],b"example.org");
}
#[test] fn udp_header_and_ipv4() {
    let h=datagram::build_vless_udp_header(&UUID,"1.2.3.4",53,1).unwrap();
    assert_eq!(&h[17..],&[0,2,0,53,1,1,2,3,4]);
}
#[test] fn ipv6_header() {
    let h=stream::build_vless_tcp_header(&UUID,"2001:db8::1",80,3).unwrap();
    assert_eq!(h.len(),38); assert_eq!(h[21],3); assert_eq!(&h[22..26],&[0x20,1,0x0d,0xb8]); assert_eq!(h[37],1);
}
#[test] fn invalid_headers_fail_closed() {
    for (h,p,k) in [("a",0,2),("bad",1,1),("bad",1,3),("a",1,9),("",1,2),("a b",1,2)] {
        assert!(stream::build_vless_tcp_header(&UUID,h,p,k).is_err());
    }
    assert!(stream::build_vless_tcp_header(&UUID,&"a".repeat(256),1,2).is_err());
}
struct Fragmented { bytes:Vec<u8>,pos:usize,step:usize,pending:bool }
impl AsyncRead for Fragmented {
    fn poll_read(mut self:Pin<&mut Self>,cx:&mut Context<'_>,b:&mut ReadBuf<'_>)->Poll<io::Result<()>> {
        if self.pending { self.pending=false;cx.waker().wake_by_ref();return Poll::Pending; }
        self.pending=true;let n=(self.bytes.len()-self.pos).min(self.step).min(b.remaining());
        b.put_slice(&self.bytes[self.pos..self.pos+n]); self.pos+=n;Poll::Ready(Ok(()))
    }
}
impl AsyncWrite for Fragmented {
 fn poll_write(self:Pin<&mut Self>,_:&mut Context<'_>,b:&[u8])->Poll<io::Result<usize>>{Poll::Ready(Ok(b.len()))}
 fn poll_flush(self:Pin<&mut Self>,_:&mut Context<'_>)->Poll<io::Result<()>>{Poll::Ready(Ok(()))}
 fn poll_shutdown(self:Pin<&mut Self>,_:&mut Context<'_>)->Poll<io::Result<()>>{Poll::Ready(Ok(()))}
}
fn reader(bytes:Vec<u8>,step:usize)->stream::VlessStream<Fragmented>{stream::VlessStream::new(Fragmented{bytes,pos:0,step,pending:true})}
#[tokio::test] async fn tcp_fragmented_response_and_payload() {
 for step in 1..20 { let mut r=reader([&[0,3,0x0a,1,0][..],b"ordinary payload"].concat(),step);
 let mut out=Vec::new();r.read_to_end(&mut out).await.unwrap();assert_eq!(out,b"ordinary payload"); }
}
#[tokio::test] async fn tcp_no_addons_small_reads() {
 let mut r=reader(vec![0,0,4,5,6],8);let mut a=[0;1];
 for n in 4..7 {r.read_exact(&mut a).await.unwrap();assert_eq!(a,[n]);}
 assert_eq!(r.read(&mut a).await.unwrap(),0);
}
#[tokio::test] async fn tcp_empty_read_does_not_consume_header() {
 let mut r=reader(vec![0,0,9],1);assert_eq!(r.read(&mut []).await.unwrap(),0);
 let mut out=Vec::new();r.read_to_end(&mut out).await.unwrap();assert_eq!(out,[9]);
}
#[tokio::test] async fn tcp_invalid_version_and_truncation() {
 for bytes in [vec![],vec![0],vec![0,2,1],vec![1,0,7]] {let mut r=reader(bytes,1);assert!(r.read_to_end(&mut Vec::new()).await.is_err());}
}
#[tokio::test] async fn tcp_writes_stay_inside_transport() {
 let (a,mut b)=tokio::io::duplex(64);let mut v=stream::VlessStream::new(a);
 v.write_all(b"unchanged").await.unwrap();v.flush().await.unwrap();let mut out=[0;9];b.read_exact(&mut out).await.unwrap();assert_eq!(&out,b"unchanged");v.shutdown().await.unwrap();
}
#[test] fn udp_all_fragment_sizes_and_addons() {
 let input=[0,3,0x0a,1,0,0,3,1,2,3,0,0,0,2,4,5];
 for step in 1..=input.len() {let mut p=datagram::VlessUdpParser::new();let mut packets=Vec::new();
 for part in input.chunks(step){packets.extend(p.parse(part).unwrap());}
 assert_eq!(packets,vec![vec![1,2,3],vec![],vec![4,5]]);p.finish().unwrap();}
}
#[test] fn udp_invalid_version_truncation_and_bounds() {
 let mut p=datagram::VlessUdpParser::new();assert!(p.parse(&[1,0]).is_err());assert!(p.parse(&[0,0]).is_err());
 for data in [&[][..],&[0],&[0,1],&[0,0,0],&[0,0,0,2,1]] {let mut p=datagram::VlessUdpParser::new();p.parse(data).unwrap();assert!(p.finish().is_err());}
 let mut p=datagram::VlessUdpParser::new();assert!(p.parse(&vec![0;131329]).is_err());
}
#[test] fn udp_maximum_length_fragmented() {
 let mut input=vec![0,0,255,255];input.extend(vec![7;65535]);let mut p=datagram::VlessUdpParser::new();let mut out=Vec::new();
 for c in input.chunks(8192){out.extend(p.parse(c).unwrap());}assert_eq!(out,vec![vec![7;65535]]);p.finish().unwrap();
}
#[tokio::test] async fn oversized_udp_send_rejected() {
 let (a,_b)=tokio::io::duplex(64);let mut d=datagram::VlessDatagram::new(a);
 assert_eq!(d.send_to(&vec![0;65536]).await.unwrap_err().kind(),io::ErrorKind::InvalidInput);
}
}
