// Qinglian Little: standard VLESS UDP-over-stream, without XUDP or Vision.
// Modified from Leaf 0.14.2; Apache-2.0.
use std::io;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use super::stream::build_request_header;

pub fn build_vless_udp_header(uuid: &[u8; 16], host: &str, port: u16, kind: u8) -> io::Result<Vec<u8>> {
    build_request_header(uuid, host, port, kind, 2)
}

pub struct VlessUdpParser { buffer: Vec<u8>, header_parsed: bool, failed: bool }
impl Default for VlessUdpParser { fn default() -> Self { Self::new() } }
impl VlessUdpParser {
    pub fn new() -> Self { Self { buffer: Vec::new(), header_parsed: false, failed: false } }
    pub fn parse(&mut self, data: &[u8]) -> io::Result<Vec<Vec<u8>>> {
        // The native receiver reads <=8192 bytes at a time. Bound retained data even
        // for malformed/fragmented input, and poison a failed parser.
        if self.failed || self.buffer.len().saturating_add(data.len()) > 131_328 {
            self.failed = true;
            return Err(io::Error::new(io::ErrorKind::InvalidData, "VLESS UDP input limit"));
        }
        self.buffer.extend_from_slice(data);
        let mut packets = Vec::new();
        let mut offset = 0;
        if !self.header_parsed {
            if self.buffer.len() < 2 { return Ok(packets); }
            if self.buffer[0] != 0 { self.failed = true; return Err(io::Error::new(io::ErrorKind::InvalidData, "unsupported VLESS response version")); }
            let end = 2 + usize::from(self.buffer[1]);
            if self.buffer.len() < end { return Ok(packets); }
            self.header_parsed = true; offset = end;
        }
        while self.buffer.len() - offset >= 2 {
            let size = usize::from(u16::from_be_bytes([self.buffer[offset], self.buffer[offset+1]]));
            if self.buffer.len() - offset < size + 2 { break; }
            packets.push(self.buffer[offset+2..offset+2+size].to_vec());
            offset += 2 + size;
        }
        if offset > 0 { self.buffer.drain(..offset); }
        Ok(packets)
    }
    pub fn finish(&self) -> io::Result<()> {
        if self.failed || !self.header_parsed || !self.buffer.is_empty() {
            Err(io::Error::new(io::ErrorKind::UnexpectedEof, "truncated VLESS UDP response"))
        } else { Ok(()) }
    }
}

pub struct VlessDatagram<S> { stream: S, parser: VlessUdpParser }
impl<S: tokio::io::AsyncRead + tokio::io::AsyncWrite + Unpin> VlessDatagram<S> {
    pub fn new(stream: S) -> Self { Self { stream, parser: VlessUdpParser::new() } }
    pub fn get_stream_mut(&mut self) -> &mut S { &mut self.stream }
    pub async fn recv_from(&mut self) -> io::Result<Vec<Vec<u8>>> {
        let mut b = [0u8; 8192]; let n = self.stream.read(&mut b).await?;
        if n == 0 { self.parser.finish()?; return Ok(Vec::new()); }
        self.parser.parse(&b[..n])
    }
    pub async fn send_to(&mut self, payload: &[u8]) -> io::Result<()> {
        let size = u16::try_from(payload.len()).map_err(|_| io::Error::new(io::ErrorKind::InvalidInput, "VLESS UDP packet too large"))?;
        self.stream.write_all(&size.to_be_bytes()).await?;
        self.stream.write_all(payload).await?;
        self.stream.flush().await
    }
}
