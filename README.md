# 轻连 Little 1.1

面向小体积的独立精简版：**包名 `io.ql.little`，仅 arm64-v8a，最低 Android 7 / API 24、4 KiB 内存页设备**。应用内置 Leaf 原生核心，无需首次运行下载核心。APK 目标不超过 10,000,000 字节。

> 本版仍为预发布。完成 VLESS 合成协议测试、离线解析、构建、签名与原生库 ABI 检查，**没有安装/界面实测，没有启动 VPN 或做真实联网验证**。界面“隧道运行中”只表示内核运行，不代表互联网已连通。

## 保留功能

- 原生 Android Views：连接、节点、订阅、设置四页。
- HTTP(S) 订阅、粘贴、系统文件选择器导入；手动刷新/切换/删除。
- Clash YAML/JSON 节点、URI、Base64、ql 混合格式；预览确认后保存。
- 节点搜索、分页选择、兼容性说明；不兼容节点保留但不能选中连接。
- 用户手动连接/断开、前台通知、可配置 IPv4 DNS、局域网直连开关。
- 私有目录原子保存；独立数据和独立发行通道，不读取/迁移轻连完整版数据。

## 协议范围

| 协议 | 支持范围 |
|---|---|
| Shadowsocks | aes-128-gcm、aes-256-gcm、chacha20-ietf-poly1305；不含插件/2022 |
| VMess | AEAD / alterId=0；aes-128-gcm、chacha20-poly1305；auto 选择 aes-128-gcm；TCP、TLS、WS、TLS+WS |
| VLESS | 标准 v0、无 flow；encryption=none；TCP、TLS、WS、TLS+WS；标准 UDP-over-stream（非 XUDP） |
| Trojan | TLS 或 TLS+WS，必须校验证书 |
| SOCKS5 | 原生 TCP/UDP，允许用户名密码；不支持 TLS/WS 链 |

UDP/DNS 需节点支持；显式 udp=false 的配置会被拒绝。**VLESS 已加入**：修订内核改用标准无 flow 请求/响应帧，支持普通 UDP-over-stream；Reality、Vision、XUDP、VLESS 新加密扩展不支持。裸 TCP/WS 不加密，需保密时使用 TLS/WSS。HY2、TUIC、WireGuard、SSR、Reality、Vision、gRPC/H2/XHTTP、SS 插件、SS2022、自定义 TLS 指纹/证书和跳过证书校验均不支持。未知参数按不兼容处理，不静默降级。

Clash **只导入 proxies 节点**，不执行规则、代理组、providers、脚本或远程内核配置。Surfboard、Age 加密订阅暂不支持。

## 网络与隐私边界

- 默认全局 IPv4；可选 RFC1918/loopback/link-local 直连。未配置 IPv6 地址族，Android 阻断 IPv6；不提供 IPv6 代理。
- Little 自身 UID 不进入隧道，避免内核连接循环；订阅下载和核心引导 DNS 走系统网络。DNS 为普通 UDP，不提供 DoH/DoT，不能宣传“DNS 全程加密”。
- 所有 TLS 校验证书。HTTP 订阅先提示风险；HTTPS 重定向到 HTTP 会拒绝。
- 每份订阅最多 2 MiB/5000 节点，最多 20 份，总原文 20 MiB；YAML 安全构造器并限制别名、深度和节点预算。
- 不含自动连接、开机启动、自动刷新、自动更新、遥测、广告、测速、壁纸、IPSec/IKEv2/L2TP、完整规则数据库或分应用设置。
- 连接前检测其它 VPN 并拒绝抢占。断开/启动失败会结束自己的 :vpn 进程以回收描述符；不会操作完整版进程。
- 不包含用户订阅、节点凭据或签名私钥。测试只使用 example.org、文档 IP 与虚构凭据。

## 下载、源码与构建

- [Little 1.1 预发布](https://github.com/guhaoxin123/qinglian/releases/tag/little-v1.1)
- [little 分支](https://github.com/guhaoxin123/qinglian/tree/little)
- [构建与依赖](BUILD.md)、[版本说明](RELEASE-1.1.md)、[许可及来源](third_party/README.md)

Little 发布使用 little-v* 标签和 qinglian-little_* 资产名，标记 prerelease / make_latest=false，**不占用完整版 /releases/latest**。每次正式发布 Little 改动时，同步提交对应源码及 APK/源码压缩包；已发布版本不原地换包。
