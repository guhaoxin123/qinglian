# 轻连 Little 1.2

面向小体积的独立精简版：**包名 `io.ql.little`，仅 arm64-v8a，最低 Android 7 / API 24、4 KiB 内存页设备**。应用内置 Leaf 和受限 Mihomo 协议核心，无需首次运行下载核心。APK 硬上限 15,000,000 字节。保留中文、英文及跟随系统的语言选项。

> 本版仍为预发布。包括解析回归、原生构造器、真实本地 TCP/UDP/TLS 回环及并发测试；实际节点测试结果见版本说明。**未安装 APK、未启动系统 VPN，未验证 TUN 端到端和 UI 生命周期**。界面“隧道运行中”只表示内核运行，不代表互联网已连通。

## 保留功能

- 原生 Android Views：连接、节点、订阅、设置四页。
- HTTP(S) 订阅、粘贴、系统文件选择器导入；手动刷新/切换/删除。
- Clash YAML/JSON、Surfboard、URI、Base64、ql 混合格式节点；预览确认后保存。
- 节点搜索、分页选择、兼容性说明；不兼容节点保留但不能选中连接。
- 用户手动连接/断开、前台通知、可配置 IPv4 DNS、局域网直连开关。
- 私有目录原子保存；独立数据和独立发行通道，不读取/迁移轻连完整版数据。

## 协议范围

| 协议 | 支持范围 |
|---|---|
| Shadowsocks | aes-128-gcm、aes-256-gcm、chacha20-ietf-poly1305；不含插件/2022 |
| VMess | AEAD / alterId=0；aes-128-gcm、chacha20-poly1305；auto 选择 aes-128-gcm；TCP、TLS、WS、TLS+WS |
| VLESS | 标准 v0；扩展 MLKEM768/X25519、Vision、uTLS、XUDP；TCP/TLS/WS，扩展核心支持 gRPC/H2 |
| Trojan | TLS 或 TLS+WS；默认校验证书 |
| SOCKS5 | 原生 TCP/UDP，允许用户名密码；不支持 TLS/WS 链 |
| TUIC | v5、BBR/Cubic/New Reno、native/QUIC UDP；可按节点请求和本地许可禁用 SNI |
| Hysteria2 / HY2 | QUIC、TLS、可选 Salamander 混淆 |

UDP/DNS 需节点支持；显式 udp=false 会被拒绝。标准 VLESS 仍走 Leaf，扩展协议经随机 256 位凭据保护的 loopback Shadowsocks AEAD 桥接到内置协议核心；没有公开控制器、远程配置执行或外部核心下载。裸 TCP/WS 的普通 VLESS 不加密，需要保密时使用 TLS/WSS。

不支持 Reality、XHTTP、WireGuard、SSR、SS 插件/SS2022、自定义证书文件、Age 加密订阅及未列出的协议选项。未知参数不静默降级；仅接受明确无功能的导出占位参数（如空 pcs、quicSecurity=none），非空证书 pin 仍拒绝。

Clash 和 Surfboard **只导入节点**，不执行规则、代理组、providers、脚本或远程内核配置。

## 网络与隐私边界

- 默认全局 IPv4；可选 RFC1918/loopback/link-local 直连。未配置 IPv6 地址族，Android 阻断 IPv6；不提供 IPv6 代理。
- Little 自身 UID 不进入隧道，避免内核连接循环；订阅下载和核心引导 DNS 走系统网络。DNS 为普通 UDP，不提供 DoH/DoT，不能宣传“DNS 全程加密”。
- TLS 默认校验证书。“允许节点跳过证书校验”默认关闭，开启前确认风险；只允许节点自身要求的 skip-cert-verify 或 TUIC disable-sni，不把普通节点变为不安全。连接通知显示风险。HTTPS 订阅及 APK 签名验证不受此开关影响。HTTP 订阅先提示风险；HTTPS 重定向到 HTTP 会拒绝。
- 每份订阅最多 2 MiB/5000 节点，最多 20 份，总原文 20 MiB；YAML 安全构造器并限制别名、深度和节点预算。
- 不含自动连接、开机启动、自动刷新、自动更新、遥测、广告、测速、壁纸、IPSec/IKEv2/L2TP、完整规则数据库或分应用设置。
- 连接前检测其它 VPN 并拒绝抢占。断开/启动失败会结束自己的 :vpn 进程以回收描述符；不会操作完整版进程。
- 发布源码和 APK 不包含用户订阅、节点凭据或签名私钥。CI 只使用虚构配置与本地回环；本机私有订阅检查只记录数量/结果，不上传原文。

## 下载、源码与构建

- [Little 1.2 预发布](https://github.com/guhaoxin123/qinglian/releases/tag/little-v1.2)
- [little 分支](https://github.com/guhaoxin123/qinglian/tree/little)
- [构建与依赖](BUILD.md)、[版本说明](RELEASE-1.2.md)、[许可及来源](third_party/README.md)

Little 发布使用 little-v* 标签和 qinglian-little_* 资产名，标记 prerelease / make_latest=false，**不占用完整版 /releases/latest**。每次正式发布 Little 改动时，同步提交对应源码及 APK/源码压缩包；已发布版本不原地换包。
