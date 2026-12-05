//! Little private diagnostics: authenticated SOCKS5 TCP to fixed HTTPS targets only.
//! Every handshake is bounded to 5s and at most 16 concurrent handshakes.
use std::{io, time::Duration};
use async_trait::async_trait;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use crate::{proxy::*, session::{Session, SocksAddr, SocksAddrWireType}};
pub struct Handler { pub username: Option<String>, pub password: Option<String> }
static SLOTS: tokio::sync::Semaphore = tokio::sync::Semaphore::const_new(16);
fn denied() -> io::Error { io::Error::new(io::ErrorKind::PermissionDenied, "private diagnostics refused") }
impl Handler {
 async fn handshake(&self, mut sess: Session, mut stream: AnyStream) -> io::Result<AnyInboundTransport> {
  let username = self.username.as_ref().filter(|s| s.as_str() == "little").ok_or_else(denied)?;
  let password = self.password.as_ref().filter(|s| s.len() == 64 && s.bytes().all(|b| b.is_ascii_hexdigit())).ok_or_else(denied)?;
  // Prove possession before the client reveals its secret, preventing loopback port squatting.
  let mut nonce = [0u8;32]; stream.read_exact(&mut nonce).await?;
  let key = ring::hmac::Key::new(ring::hmac::HMAC_SHA256,password.as_bytes());
  let mut proof = b"little-diagnostic-v1".to_vec(); proof.extend_from_slice(&nonce);
  stream.write_all(ring::hmac::sign(&key,&proof).as_ref()).await?;
  let mut head = [0;2]; stream.read_exact(&mut head).await?;
  if head[0] != 5 || head[1] == 0 { return Err(denied()); }
  let mut methods = vec![0;head[1] as usize]; stream.read_exact(&mut methods).await?;
  if !methods.contains(&2) { stream.write_all(&[5,255]).await?; return Err(denied()); }
  stream.write_all(&[5,2]).await?;
  stream.read_exact(&mut head).await?;
  if head[0] != 1 || head[1] == 0 { return Err(denied()); }
  let mut user = vec![0;head[1] as usize]; stream.read_exact(&mut user).await?;
  let len = stream.read_u8().await?; if len == 0 { return Err(denied()); }
  let mut pass = vec![0;len as usize]; stream.read_exact(&mut pass).await?;
  let mut diff = (pass.len() ^ password.len()) | (user.len() ^ username.len());
  for (i,b) in password.as_bytes().iter().enumerate() { diff |= (*b ^ pass.get(i).copied().unwrap_or(0)) as usize; }
  for (i,b) in username.as_bytes().iter().enumerate() { diff |= (*b ^ user.get(i).copied().unwrap_or(0)) as usize; }
  pass.fill(0);
  if diff != 0 { stream.write_all(&[1,1]).await?; return Err(denied()); }
  stream.write_all(&[1,0]).await?;
  let mut request = [0;3]; stream.read_exact(&mut request).await?;
  if request != [5,1,0] { return Err(denied()); }
  let address = SocksAddr::read_from(&mut stream,SocksAddrWireType::PortLast).await?;
  match &address {
   SocksAddr::Domain(host,443) if matches!(host.as_str(),"www.cloudflare.com" | "speed.cloudflare.com" | "api.ipify.org") => (),
   _ => return Err(denied()),
  }
  stream.write_all(&[5,0,0,1,0,0,0,0,0,0]).await?;
  sess.destination = address;
  Ok(InboundTransport::Stream(stream,sess))
 }
}
#[async_trait]
impl InboundStreamHandler for Handler {
 async fn handle<'a>(&'a self,sess:Session,stream:AnyStream)->io::Result<AnyInboundTransport> {
  let _slot = SLOTS.try_acquire().map_err(|_| denied())?;
  tokio::time::timeout(Duration::from_secs(5),self.handshake(sess,stream)).await
   .map_err(|_| io::Error::new(io::ErrorKind::TimedOut,"private diagnostic handshake timed out"))?
 }
}
#[cfg(test)]
mod little_diagnostics {
 use super::*;
 fn hello(host:&str,port:u16,cmd:u8,secret:u8)->Vec<u8> {
  let mut b=vec![7;32];b.extend([5,1,2,1,6]);b.extend(b"little");b.push(64);b.extend([secret;64]);
  b.extend([5,cmd,0,3,host.len() as u8]);b.extend(host.as_bytes());b.extend(port.to_be_bytes());b
 }
 async fn check(bytes:Vec<u8>,auth:bool)->bool {
  let (mut client,server)=tokio::io::duplex(2048);
  let h=Handler{username:if auth{Some("little".into())}else{None},password:if auth{Some("a".repeat(64))}else{None}};
  let exchange=async {client.write_all(&bytes).await.unwrap();client.shutdown().await.unwrap();let mut reply=vec![];client.read_to_end(&mut reply).await.unwrap();if bytes.len()>=32&&auth {let key=ring::hmac::Key::new(ring::hmac::HMAC_SHA256,"a".repeat(64).as_bytes());let mut data=b"little-diagnostic-v1".to_vec();data.extend(&bytes[..32]);assert!(reply.len()>=32);ring::hmac::verify(&key,&data,&reply[..32]).unwrap();}};
  let run=async {h.handle(Session::default(),Box::new(server)).await.is_ok()};
  let (_,ok)=tokio::join!(exchange,run);ok
 }
 #[tokio::test] async fn permitted_hosts() {for host in ["www.cloudflare.com","speed.cloudflare.com","api.ipify.org"] {assert!(check(hello(host,443,1,b'a'),true).await);}}
 fn prefix(b:Vec<u8>)->Vec<u8>{let mut v=vec![7;32];v.extend(b);v}
 #[tokio::test] async fn no_socks4_or_no_auth() {assert!(!check(prefix(vec![4,1,0,80]),true).await);assert!(!check(prefix(vec![5,1,0]),true).await);assert!(!check(hello("www.cloudflare.com",443,1,b'a'),false).await);}
 #[tokio::test] async fn wrong_secret_refused() {assert!(!check(hello("www.cloudflare.com",443,1,b'b'),true).await);}
 #[tokio::test] async fn no_udp_or_other_ports() {assert!(!check(hello("www.cloudflare.com",443,3,b'a'),true).await);assert!(!check(hello("www.cloudflare.com",80,1,b'a'),true).await);}
 #[tokio::test] async fn no_arbitrary_destination() {for host in ["127.0.0.1","localhost","example.com","www.cloudflare.com.evil"] {assert!(!check(hello(host,443,1,b'a'),true).await);}}
 #[tokio::test] async fn truncated_requests_refused() {let b=hello("www.cloudflare.com",443,1,b'a');for len in [0,1,2,5,10,31,32,33,34,37,42,102,107,b.len()-1] {assert!(!check(b[..len].to_vec(),true).await);}}
}
