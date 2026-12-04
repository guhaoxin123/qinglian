// Qinglian Little: standard VLESS v0, no flow / Vision / raw TLS bypass.
// Modified from Leaf 0.14.2; Apache-2.0. All payload stays inside its transport.
use std::{io, net::{Ipv4Addr, Ipv6Addr}, pin::Pin, task::{Context, Poll}};
use tokio::io::{AsyncRead, AsyncWrite, ReadBuf};

pub fn build_request_header(uuid: &[u8; 16], host: &str, port: u16, kind: u8, command: u8) -> io::Result<Vec<u8>> {
    if port == 0 || ![1, 2].contains(&command) {
        return Err(io::Error::new(io::ErrorKind::InvalidInput, "invalid VLESS command/port"));
    }
    let mut h = Vec::with_capacity(278);
    h.push(0); h.extend_from_slice(uuid); h.push(0); // Version, UUID, empty addons.
    h.push(command); h.extend_from_slice(&port.to_be_bytes()); h.push(kind);
    match kind {
        1 => h.extend_from_slice(&host.parse::<Ipv4Addr>().map_err(|_| io::Error::new(io::ErrorKind::InvalidInput, "invalid IPv4"))?.octets()),
        2 => {
            if host.is_empty() || host.len() > 255 || !host.is_ascii() || host.bytes().any(|b| b <= 32 || b == 127) {
                return Err(io::Error::new(io::ErrorKind::InvalidInput, "invalid domain"));
            }
            h.push(host.len() as u8); h.extend_from_slice(host.as_bytes());
        }
        3 => h.extend_from_slice(&host.parse::<Ipv6Addr>().map_err(|_| io::Error::new(io::ErrorKind::InvalidInput, "invalid IPv6"))?.octets()),
        _ => return Err(io::Error::new(io::ErrorKind::InvalidInput, "invalid address type")),
    }
    Ok(h)
}

pub fn build_vless_tcp_header(uuid: &[u8; 16], host: &str, port: u16, kind: u8) -> io::Result<Vec<u8>> {
    build_request_header(uuid, host, port, kind, 1)
}

pub struct VlessStream<S> {
    stream: S,
    header: [u8; 2],
    header_read: usize,
    addons_left: usize,
    header_done: bool,
    failed: bool,
}
impl<S> VlessStream<S> {
    pub fn new(stream: S) -> Self {
        Self { stream, header: [0; 2], header_read: 0, addons_left: 0, header_done: false, failed: false }
    }
}
impl<S: AsyncRead + AsyncWrite + Unpin> AsyncRead for VlessStream<S> {
    fn poll_read(self: Pin<&mut Self>, cx: &mut Context<'_>, buf: &mut ReadBuf<'_>) -> Poll<io::Result<()>> {
        let t = self.get_mut();
        if buf.remaining() == 0 { return Poll::Ready(Ok(())); }
        if t.failed { return Poll::Ready(Err(io::Error::new(io::ErrorKind::InvalidData, "invalid VLESS response"))); }
        while t.header_read < 2 {
            let mut tmp = ReadBuf::new(&mut t.header[t.header_read..]);
            match Pin::new(&mut t.stream).poll_read(cx, &mut tmp) {
                Poll::Pending => return Poll::Pending,
                Poll::Ready(Err(e)) => return Poll::Ready(Err(e)),
                Poll::Ready(Ok(())) => {
                    let n = tmp.filled().len();
                    if n == 0 { t.failed = true; return Poll::Ready(Err(io::Error::new(io::ErrorKind::UnexpectedEof, "truncated VLESS response header"))); }
                    t.header_read += n;
                }
            }
        }
        if !t.header_done {
            if t.header[0] != 0 { t.failed = true; return Poll::Ready(Err(io::Error::new(io::ErrorKind::InvalidData, "unsupported VLESS response version"))); }
            t.addons_left = usize::from(t.header[1]);
            t.header_done = true;
        }
        while t.addons_left > 0 {
            let mut scratch = [0u8; 255];
            let mut tmp = ReadBuf::new(&mut scratch[..t.addons_left]);
            match Pin::new(&mut t.stream).poll_read(cx, &mut tmp) {
                Poll::Pending => return Poll::Pending,
                Poll::Ready(Err(e)) => return Poll::Ready(Err(e)),
                Poll::Ready(Ok(())) => {
                    let n = tmp.filled().len();
                    if n == 0 { t.failed = true; return Poll::Ready(Err(io::Error::new(io::ErrorKind::UnexpectedEof, "truncated VLESS response addons"))); }
                    t.addons_left -= n;
                }
            }
        }
        Pin::new(&mut t.stream).poll_read(cx, buf)
    }
}
impl<S: AsyncRead + AsyncWrite + Unpin> AsyncWrite for VlessStream<S> {
    fn poll_write(self: Pin<&mut Self>, cx: &mut Context<'_>, b: &[u8]) -> Poll<io::Result<usize>> { Pin::new(&mut self.get_mut().stream).poll_write(cx, b) }
    fn poll_flush(self: Pin<&mut Self>, cx: &mut Context<'_>) -> Poll<io::Result<()>> { Pin::new(&mut self.get_mut().stream).poll_flush(cx) }
    fn poll_shutdown(self: Pin<&mut Self>, cx: &mut Context<'_>) -> Poll<io::Result<()>> { Pin::new(&mut self.get_mut().stream).poll_shutdown(cx) }
}
