# 轻连 Little 1.2 · VLESS 扩展 / TUIC / HY2（预发布）

独立包名 **io.ql.little**，versionCode **3**；沿用 Little 1.0/1.1 的签名，不替换轻连完整版。

## 下载与平台

- **APK：8,197,432 字节，约 8.20 MB / 7.82 MiB**，低于 15,000,000 字节上限。
- 安装包：`qinglian-little_1.2-arm64.apk`；核心已内置，**不需要首次运行下载核心**。
- 平台：arm64-v8a、Android 7+、4 KiB 内存页设备；16 KiB 设备尚未开放。
- 源码：`qinglian-little_1.2-source.tgz`，包含应用、原生集成、锁定依赖源码、许可及测试证据；源码包较大，不影响 APK 大小。
- 标签 `little-v1.2`，开发分支 `little`；三个附件同时提供 APK、源码和 SHA256SUMS.txt。

## 本次变化

1. 新增受限内置协议核心：VLESS MLKEM768/X25519、Vision/uTLS/XUDP、扩展 gRPC/H2，TUIC v5，Hysteria2/HY2；普通 VLESS、SS、VMess、Trojan、SOCKS5 继续保留。具体可接受参数见 README，Reality/XHTTP 等仍拒绝，不静默降级。
2. 扩展核心通过随机 256 位凭据保护的 loopback Shadowsocks AEAD TCP/UDP 桥接连接；有限连接数、队列、超时及鉴权重放防护，不开放远程控制器。
3. 保留 **中文 / English / 跟随系统**；设置新增“允许节点跳过证书校验”，**默认关闭、开启前警告**。仅允许节点明确要求的跳过校验/TUIC 禁用 SNI，不降低普通节点的 TLS 校验；HTTPS 订阅与 APK 签名验证不受影响。
4. 修正 ql、Surfboard、URI/Base64 和 Clash 导入的边界、参数类型与导出占位符兼容性；未知或不支持的配置明确标记，不能选择连接。
5. 保留包名/证书固定检查、独立数据、IPv4 DNS、局域网直连与检测其它 VPN 后拒绝抢占。

## 前两份订阅与验证结果

只公开计数和结果，**不公开订阅 URL、token、节点地址/凭据**。

- 前两份订阅各 9 个节点：6 个 VLESS MLKEM WS/TLS + 3 个 TUIC。各 6 个 VLESS 在严格校验策略下可构造；3 个 TUIC 自身要求不安全选项，只有本地明确开启许可才允许使用。
- 使用 APK 同一原生协议库，在独立进程通过鉴权桥接执行 **example.com HTTPS HEAD + UDP DNS**。HTTPS 目标始终进行主机名与证书链校验。
- 有效完整轮：18 个节点中 **17 个 HTTPS、16 个 DNS 通过**；其中两个 TUIC 发生临时传输失败/超时。随后仅重试这两个节点，**两者 HTTPS 与 DNS 均通过**。因此 18 个节点均有成功记录，但不是一次全部通过，也不是稳定性保证。
- 更早一轮测试因独立 JVM 默认信任库路径无效而产生 HTTPS 测试环境错误；修正测试工具以加载 Android 系统根证书后重测，没有使用 trust-all。所有轮次记录均保留。
- 其余三份订阅进行了导入和原生构造检查，**未逐节点联网**。五份订阅的可支持节点数（严格 / 明确许可）分别为 6/9、6/9、329/358、371/401、415/463；不代表订阅中所有节点都兼容或可达。

其他检查：
- OpenJDK 与 Android ART **各 538 项离线断言通过**。
- 每个环境：10 份 Leaf 配置解析、8 份扩展协议构造、2 份原生严格策略拒绝、JNA/ABI 检查通过。
- 私有订阅扩展协议构造数 9、9、0、106、102，原生拒绝数均为 0（仅对 Java 已接受的扩展配置检查）。
- 原生 CI 普通与 race 的 TCP/UDP/TLS 回环、权限与边界测试通过；沿用 Leaf 的 13 项 Rust 协议测试证据。
- APK 包名/版本、体积、v2/v3 签名、固定输入哈希、构建输入和 APK 条目核验通过；未打包测试类、用户节点或签名凭据。

**尚未安装 APK、未操作真实界面、未启动系统 VPN/TUN。真实节点验证仅覆盖独立协议桥接，不覆盖整条 TUN → Leaf → 桥接链路，也未验证系统授权/通知、断线恢复、网络切换或长期稳定性。** 仍标记预发布；“隧道运行中”不证明互联网可用。HY2 通过构造和本地测试，但本轮没有真实 HY2 服务器成功记录。

[验证清单](https://github.com/guhaoxin123/qinglian/blob/little-v1.2/VERIFICATION-1.2.json) · [协议核心 CI](https://github.com/guhaoxin123/qinglian/actions/runs/47479878232) · [构建说明](https://github.com/guhaoxin123/qinglian/blob/little-v1.2/BUILD.md)

## SHA-256 与许可

APK：
`6b7070935cc1a78c4a9596c5f6f9200d48d532633ff56057a4f7081a3aac295f`

签名证书（延续 Little 1.0/1.1）：
`0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951`

源码归档哈希见附件 `SHA256SUMS.txt`。组合发行遵守 GPLv3，保留各依赖原许可；对应源码与构建脚本随发行版提供。自建可修改证书 pin 并使用自己的签名，私钥不随源码分发。

## 发行隔离

只更新 `little` 分支，新增 `little-v1.2` 预发布，`make_latest=false`。不修改完整版 `main`、`v2.5`、`/releases/latest`，也不改写 Little 1.0/1.1 的标签和资产。用户现有应用、VPN 和配置未被修改。
