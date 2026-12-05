# Little 1.2 protocol trial — not yet shipped

This work-in-progress adds a restricted C/JNA bridge around selected Mihomo
outbound adapters. It is not the full Mihomo app and does not enable a controller,
profile fetching, remote configuration, rule providers, plugins, or a TUN.
Leaf remains responsible for TUN; the planned local bridge uses a new random
256-bit password for loopback Shadowsocks AEAD TCP/UDP on every VPN start.

Upstream: https://github.com/MetaCubeX/mihomo/tree/0455d0d28c4526937380505153e65a843d8612e8
Source archive SHA-256: a6a5542bbe4e53d3ded82cf21f8dd31185cb3c2da1dbb223f07c05b97a1bf905
Upstream license: GPL-3.0, retained in the source archive and LICENSE.mihomo.
Little bridge additions in this directory are GPL-3.0-or-later.
A distributed combined Little build containing this core must comply with GPLv3,
including corresponding source; earlier Little release assets are unchanged.

Supported trial constructors: VLESS (MLKEM768/X25519, TLS/uTLS, WS/gRPC/H2),
TUIC v5, Hysteria2. Standard existing protocols continue through Leaf.
All TLS verifies certificates. Skip-cert-verify, TUIC disable-SNI, unknown
configuration fields, Reality, external certificate/key files and plugins are
rejected. The supplied insecure TUIC settings are intentionally incompatible.

The CI only builds and tests synthetic example.org configurations; it does not
connect to real nodes or start a VPN. Compile success is NOT connectivity proof.
Current runtime/UDP handling is a prototype pending further offline review.
No credentials, user subscriptions, signing keys or tokens belong in CI.
Final APK hard ceiling: 15,000,000 bytes. Chinese and English UI are required.
APK signing certificate continuity is required before any release is uploaded.
