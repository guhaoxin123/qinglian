#!/usr/bin/env python3
"""Apply reviewed Little overrides to a fresh, hash-verified Leaf source tree."""
from pathlib import Path
import sys, shutil
root = Path(sys.argv[1]).resolve()
base = Path(__file__).resolve().parent

def replace(file, old, new):
    p = root / file
    text = p.read_text()
    if text.count(old) != 1:
        raise SystemExit(f"patch mismatch: {file}: {old!r}")
    p.write_text(text.replace(old, new))

for name in ['stream.rs', 'datagram.rs']:
    shutil.copyfile(base/'overrides'/name, root/'leaf/src/proxy/vless'/name)
replace('leaf/src/proxy/vless/outbound/stream.rs',
    'let header = build_vless_tcp_header(&uuid_bytes, &host, port, addr_type);',
    'let header = build_vless_tcp_header(&uuid_bytes, &host, port, addr_type)?;')
replace('leaf/src/proxy/vless/outbound/stream.rs',
    'VlessStream::new(\n            stream,\n            uuid_bytes,\n            Some(sess.vision_read_raw.clone()),\n        )',
    'VlessStream::new(stream)')
replace('leaf/src/proxy/vless/outbound/datagram.rs',
    'let header = build_vless_udp_header(&uuid_bytes, &host, port, addr_type);',
    'let header = build_vless_udp_header(&uuid_bytes, &host, port, addr_type)?;')
replace('leaf/src/proxy/vless/outbound/datagram.rs',
    'let packets = self.parser.parse(&io_buf[..n]);',
    'let packets = self.parser.parse(&io_buf[..n])?;')
replace('leaf/src/proxy/vless/outbound/datagram.rs',
    'warn!("VLESS UDP Recv EOF from server");',
    'self.parser.finish()?;')
replace('leaf/src/proxy/vless/outbound/datagram.rs',
    'let payload_len = buf.len() as u16;',
    'let payload_len = u16::try_from(buf.len()).map_err(|_| io::Error::new(io::ErrorKind::InvalidInput, "VLESS UDP packet too large"))?;')
replace('leaf/src/proxy/vless/outbound/datagram.rs',
    '            debug!("VLESS UDP Sending Header: {:02x?}", header);\n', '')
replace('leaf/src/proxy/vless/outbound/datagram.rs', 'use tracing::{debug, warn};', '')
# No credentials are logged; no TLS raw-copy flag is ever enabled by VLESS.
replace('Cargo.toml', '    "leaf-cli",\n', '')
replace('Cargo.toml', '    "leaf-plugins/shadowsocks",\n', '')
replace('Cargo.toml', 'default-members = ["leaf-cli"]', 'default-members = ["leaf-ffi"]')
replace('Cargo.toml', 'opt-level = 3', 'opt-level = "z"')
replace('Cargo.toml', '# codegen-units = 1', 'codegen-units = 1')
replace('leaf-ffi/Cargo.toml', 'crate-type = ["staticlib", "dylib"]', 'crate-type = ["cdylib"]')
replace('leaf-ffi/Cargo.toml', '[features]', '''[features]
little = ["leaf/config-json", "leaf/inbound-tun", "leaf/inbound-socks", "leaf/outbound-direct", "leaf/outbound-drop", "leaf/outbound-chain", "leaf/outbound-shadowsocks", "leaf/outbound-vmess", "leaf/outbound-vless", "leaf/outbound-trojan", "leaf/outbound-socks", "leaf/outbound-tls", "leaf/outbound-ws", "leaf/ring-aead", "leaf/rustls-tls", "leaf/rustls-tls-ring"]''')
# Private diagnostics: disable SOCKS4/UDP and require authenticated loopback TCP.
shutil.copyfile(base/'overrides/diagnostic-socks.rs', root/'leaf/src/proxy/socks/inbound/stream.rs')
replace('leaf/src/app/inbound/manager.rs',
    '                    let stream = Arc::new(socks::inbound::StreamHandler { username, password });\n                    let datagram = Arc::new(socks::inbound::DatagramHandler);',
    '''                    if inbound.address != "127.0.0.1" || inbound.port == 0 || username.as_deref() != Some("little") || password.as_ref().map(|s| s.len()) != Some(64) {
                        return Err(anyhow!("private diagnostics requires authenticated loopback TCP"));
                    }
                    let stream = Arc::new(socks::inbound::StreamHandler { username, password });''')
replace('leaf/src/app/inbound/manager.rs',
    '                        Some(stream),\n                        Some(datagram),\n                    ));\n                    handlers.insert(tag.clone(), handler);\n                }\n                #[cfg(feature = "inbound-http")]',
    '                        Some(stream),\n                        None,\n                    ));\n                    handlers.insert(tag.clone(), handler);\n                }\n                #[cfg(feature = "inbound-http")]')
# Optional, unused Reality repos are not needed even during dependency resolution.
replace('leaf/Cargo.toml', '    "outbound-reality",\n', '')
replace('leaf/Cargo.toml', 'outbound-reality = ["reality", "reality-rustls", "webpki-roots", "rustls-pemfile", "hex", "base64"]', 'outbound-reality = [] # deliberately unavailable in Little')
replace('leaf/Cargo.toml', 'reality = { git = "https://github.com/eycorsican/reality-rs.git", optional = true }\n', '')
replace('leaf/Cargo.toml', 'reality-rustls = { package = "rustls", git = "https://github.com/eycorsican/reality-rustls.git", branch = "reality-rebase-0.23.36", optional = true, default-features = false, features = ["ring", "std", "tls12", "logging"] }\n', '')
replace('leaf/Cargo.toml', 'branch = "pr-16-initialize-unfilled"', 'rev = "25e6ad4019dc74119f68a106e3eb5625b0a8c8d4"')
if (base/'Cargo.lock').exists():
    shutil.copyfile(base/'Cargo.lock', root/'Cargo.lock')
print('Applied Little standard-VLESS overrides and minimal-feature cdylib build')
