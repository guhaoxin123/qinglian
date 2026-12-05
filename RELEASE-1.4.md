# 轻连 Little 1.4 · 应用排除 / 节点测速 / 出口 IP（预发布）

独立包名 **io.ql.little**，versionCode **5**；保留中文 / English / 跟随系统，沿用 Little 1.0–1.3 签名，不替换轻连完整版。

## 下载

- **APK：8,226,104 字节，约 8.23 MB / 7.85 MiB**，低于 15,000,000 字节上限。
- 安装包：`qinglian-little_1.4-arm64.apk`；arm64-v8a、Android 7+、4 KiB 内存页设备。核心全部内置，无需首次运行下载。
- 源码包：`qinglian-little_1.4-source.tgz`，包含应用/原生改动、锁定依赖源码、许可、构建工具和验证证据；源码体积不受 APK 的 15 MB 限制。
- 标签 `little-v1.4`、分支 `little`；附件另有 `SHA256SUMS.txt`。

## 新功能与入口

### 1. 排除 VPN 的应用

**设置 → 排除 VPN 的应用 → 选择排除应用**。先断开连接，搜索应用名称/包名并勾选，保存后下次手动连接生效。默认不额外排除，最多 500 个包；已卸载/不可见选择保留，当前会话跳过，重装后重新连接生效。旧订阅、节点选择、语言和自动更新设置保留，写入失败回滚；授权等待期间策略变化会拒绝旧连接请求。

排除的应用直接使用系统网络，可能暴露直连 IPv4/IPv6。共享 UID 的应用会一起绕过，仅作用于当前 Android 用户；不管理其他用户或工作资料。Little 自身固定排除以防内核回环。系统“阻止未使用 VPN 的连接”可能阻止排除应用联网。新增 QUERY_ALL_PACKAGES 仅用于本机选择器，不上传应用清单。

### 2. 节点下载测速

先连接 Little，在 **连接页 → 网络检测 → 节点下载测速** 手动确认。通过当前节点向 Cloudflare 发起单连接 HTTPS 下载，最多 **10 MiB 正文或 10 秒**，协议开销另计，可能消耗移动流量。显示 Mbps、MiB/s、采样量和响应耗时；均速包含建连/TLS 时间，短样本不代表峰值或上传速度。

### 3. 节点出口 IP 检测

**连接页 → 网络检测 → 节点出口 IP 检测**。经当前节点读取 Cloudflare，失败时尝试 ipify，仍走同一节点，总预算 **20 秒**。显示出口 IP 和可用的国家/地区代码；不做定位，也不是完整 DNS / IPv6 泄漏检测，不代表排除应用的路径。检测服务看到的是节点出口 IP。

检测每次确认、单任务、可取消；退到后台取消，连接改变后结果失效；不保存历史。无后台测速、批量探测或遥测。**不会回退直连**：Little 自身普通网络请求绕过 VPN，但检测使用每会话随机凭据保护的本地通道，明确交给 Leaf 的 proxy 出站，规则优先于局域网绕过。新原生入口双向鉴权、仅 loopback 和三个固定域名的 TCP 443；目标 HTTPS 严格校验证书/主机名，不跟随重定向，节点的证书例外开关不影响检测目标校验。

## 保留功能与验证

保留 1.3 订阅自动更新及 1.2 的协议范围、证书许可设置；受限协议库、JNA、SnakeYAML 与签名未改。Leaf 仅增加受限检测入口，固定锁和标准 VLESS 修订保留。

- OpenJDK 与 Android ART **各 538 项原有离线 + 110 项订阅 + 98 项 1.4 功能断言通过**。
- 每种运行时 **19 项 Java→Rust 回环联调通过**：双向鉴权、固定目标、错误会话与 UDP/任意目标拒绝、明确路由到 localhost 虚构节点、TLS 明文降级拒绝与核心关闭。
- **50 项 ART 存储/任务配置断言通过**，含应用排除跨进程快照、无效保存回滚；每个环境另有 11 份 Leaf 解析、8 份扩展协议构造和 2 份严格策略拒绝。
- 原生 CI **6 项生产检测入口测试 + 13 项标准 VLESS codec 测试通过**，来源和证据随源码提供。
- 包名/版本、体积、v2/v3 签名连续性已核验；发布前核对构建输入、APK 内容、源码归档和敏感信息。

**本次没有安装/升级 APK，没有操作真实应用清单/UI、启动系统 VPN/TUN、真实订阅任务或访问公网测速/IP 服务。** 尚未验证系统分应用路由、共享 UID/lockdown/重装效果、UI 生命周期、端到端公网测速，以及真实后台调度/网络稳定性。localhost/模型测试不等于这些场景通过，继续标记预发布。1.2 的历史真实节点结果仅见旧版本说明。

[验证清单](https://github.com/guhaoxin123/qinglian/blob/little-v1.4/VERIFICATION-1.4.json) · [使用说明](https://github.com/guhaoxin123/qinglian/blob/little-v1.4/README.md) · [构建说明](https://github.com/guhaoxin123/qinglian/blob/little-v1.4/BUILD.md)

## SHA-256 与发行隔离

APK：`081f6e4b8538f3e5b50caf431b11688c236e97722107a97ab2c73e44c6bb9492`

签名证书：`0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951`

源码归档哈希见附件 SHA256SUMS.txt。GPLv3 组合分发，保留依赖原许可和完整对应源码；不含签名私钥、token、用户订阅或节点凭据。

仅更新 little 分支，新增 little-v1.4 预发布，make_latest=false。保留完整版 main / v2.5 / releases/latest 和 Little 1.0–1.3 标签、说明及资产，不原地换包；不修改用户已安装应用、VPN 或配置。

## English summary

Adds local per-app VPN exclusions (Settings; next manual connection), a consent-based single-connection download test (up to 10 MiB / 10 s), and exit-IP checking (Cloudflare, then ipify; up to 20 s). Diagnostics explicitly use the connected node with no direct fallback and strict target HTTPS verification. Excluded/shared-UID apps may expose direct IPs or be blocked by Android VPN lockdown. Results stay in memory; backgrounding cancels the test. APK is 8.23 MB, same signing identity, bilingual UI retained. This is a prerelease: isolated JVM/ART/native loopback tests passed, but APK installation, actual system VPN/app routing, UI lifecycle and public diagnostic services were not tested in this release.
