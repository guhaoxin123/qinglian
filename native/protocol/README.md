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
TLS verifies certificates by default. Only the saved, explicit app permission
AllowInsecure permits a node's requested SkipCertVerify or TUIC DisableSNI.
Permission alone never disables verification; DisableSNI is TUIC-only and is
recognized as a verification bypass. HTTPS subscription checks and APK signatures
are unaffected. Unknown fields, Reality, external keys/files and plugins fail closed.

CI uses synthetic configs and loopback TCP/UDP/TLS tests, including race detection,
AEAD auth/replay, bounded queues and stop/restart. It never contacts real nodes
or starts a VPN. Passing tests are NOT proof that a subscription server is online.
UDP uses authenticated per-source+destination flows with bounded nonblocking
queues, deadlines and cancellation. Unauthenticated datagrams cannot allocate
outbound flows. The local replay window retains the latest 4096 valid salts.
No credentials, user subscriptions, signing keys or tokens belong in CI.
Final APK hard ceiling: 15,000,000 bytes. Chinese and English UI are required.
APK signing certificate continuity is required before any release is uploaded.
