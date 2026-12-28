# 轻连 LitLink

轻量级 Android 代理客户端，Clash 内核（mihomo）+ TUN 转发，支持 Clash / Surfboard / v2ray URI / ql 混合订阅。包名 `io.ghx.vpn`，Android 7.0+，arm64。独立的系统 IKEv2 功能需要 Android 11+ 和设备 IPsec 隧道支持；Age 加密订阅需要 Android 8+

## 当前版本：2.8

- **更新下载支持镜像源**：直连 GitHub 优先，失败时按顺序回落到 `ghfast.top`、`gh-proxy.com`（元数据可用 `cdn.gh-proxy.com`）；镜像只改变线路，字节仍须匹配 GitHub 的 SHA-256、大小、包名、版本递增和原签名，安装仍由你确认。镜像/CDN 能看到直连 IP。
- **应用内 Cloudflare 测速**：首页「Cloudflare 测速」→「开始」，确认后打开官方网页。不再运行旧原生测速；离开页面即关闭，返回不自动恢复。可能消耗大量流量，Cloudflare 接收连接 IP/测量数据。此页不强制经过选中节点，请核对网页出口 IP。

- **应用壁纸透明，不模糊**：设置 → 外观 → Aero 与自定义壁纸。透明度 0–100%，默认 35%；0% 显示图片，100% 只保留应用主题底色。只改变壁纸图片，不改变系统壁纸、原图或文字/按钮透明度。Aero 卡片采用半透明底色与细边高光，不采样或模糊背景。
- **短动效**：有限的入场、按压和内容变化动画；可关闭，尊重系统关闭动画和省电模式，不延迟业务点击。
- **订阅编辑**：修改名称、URL、更新分钟数和可选的 `AGE-SECRET-KEY-…`。Age v1 X25519 支持二进制和文本装甲；私钥通过 Android Keystore 加密保存，完整认证、UTF-8 和订阅校验成功后才替换缓存。
- **分钟数输入框**：取消 / 确认，接受 0–2147483647 的整数；0 关闭、最短 1 分钟，全局 0 暂停所有订阅自动更新。Android 非精确调度可能延迟，并非保证每分钟执行。
- **IKEv2/IPsec PSK 与用户名/密码**：设置中独立入口，使用 Android 公共 `VpnManager` 接口。先保存，再手动确认连接和系统授权；保存、退出、取消授权不会连接。与首页代理 VPN 互斥。**L2TP/IPsec 尚未实现，不能连接。**
- **原功能保留**：34 项覆写、订阅与节点选择、统计、ql 转换、分应用绕过、更新、日志、原签名校验和所有导入入口。

[2.8 发行与验证范围](RELEASE-2.8.md) · [透明壁纸与动效设计](AERO-DESIGN.md) · [依赖、许可与构建](BUILD-DEPENDENCIES.md)

## IKEv2 使用边界

- PSK 按输入的 UTF-8 文本使用，不做隐式 Base64/十六进制转换。用户名/密码模式使用系统根证书或一张有效 PEM CA；不提供“信任所有证书”。
- 配置与密码在本机加密保存。留空保留原秘密仅适用于认证类型和对应服务器/身份等绑定字段未改变的情形；输入框不回显已存秘密。
- 连接只使用已保存配置。代理订阅、规则、节点选择、排除应用和代理流量统计**不适用于**系统 IKEv2。
- Android 13+ 使用公开状态接口；Android 11/12 只能显示“已请求”，不能据此宣称连接成功。停止后再切换 VPN；这些版本在系统外部断开后，应用仍可能要求显式停止以清除保守状态。
- 一个应用内的代理/IKEv2 请求使用带令牌的互斥控制；未完成的授权请求有超时，旧页面/旧回调不能释放新请求。
- **本轮没有开启 VPN，没有对真实服务器进行 IKEv2 握手、认证、路由、DNS 或流量验证。** 离线测试和表单检查不证明实际连通。

## 保留功能

- 多订阅、手动刷新、文件/链接/粘贴导入，远程 URL 保存供以后更新。编辑保存不下载、不切换节点、不重载 VPN，刷新失败保留旧缓存。
- Clash YAML、Surfboard conf、v2ray URI/Base64 列表和显式 ql 包装；保守结构检查不是完整 YAML 校验器。
- 节点记忆、测速排序，规则/全局/直连模式，分应用绕过；首页统计不主动启动内核。
- 34 项覆写全部支持“不修改”；它指沿用轻连生成配置，不保证原样沿用订阅文本。内置 DNS 模式会接管其它 DNS 项，代理 TUN 仍为 IPv4-only；远程/CORS 控制接口强制 Secret 检查。
- 中文/English、跟随系统/浅色/深色、Material You、自定义配色、手机窄栏和平板有界内容区。
- 应用更新来自 `guhaoxin123/qinglian` 正式发行版（直连优先，失败时用固定镜像线路）；下载、安装需确认。授权返回后仍需再次点击安装，缓存 APK 重新校验。
- 日志读取有界、可取消，分享前确认并脱敏；仍需人工检查。反馈与作者主页入口保留。
- 开机/覆盖升级接收器仅检查到期订阅，不自动开启 VPN；覆盖安装也可能触发该订阅检查。

## ql 与普通 URI 列表

只有明确的 `ql://` / `ql:` 包装才提供 ql 格式证据。无标记的 URI 列表，即使同一行多个链接、协议混合、使用空格/逗号/分号/竖线/转义换行/首尾相连，或外套一至两层 Base64，也仍是 **v2ray**。

若需要 ql，在订阅卡片横向操作栏点“转换为 ql”并确认。转换校验前后完整节点参数相同，只加包装；不下载、不切换节点、不连接 VPN。刷新保留 ql 格式，远端变成其它不兼容格式时拒绝更新并保留旧缓存。

## 构建与测试

项目在 Android 设备上通过 shell 用户构建，无 Gradle。SDK/JDK/D8/aapt2/apksigner 工具链、原生库和原签名私钥不在源码包中；两项固定版本 Java 依赖包含在源码包中，其哈希、来源与许可见 [构建文档](BUILD-DEPENDENCIES.md)。这不是无需外部输入、已证明逐字节可复现的完整原生构建。

```sh
sh tools/test-offline.sh
node tools/testsrc/AuditTunContract.js
node tools/testsrc/AuditAeroContract.js
node tools/testsrc/AuditOverrideContract.js
KEYSTORE_PASSWORD='<原密钥口令，仅本机输入>' sh tools/build.sh
```

JVM 测试只使用合成数据、假网络和必要的 Android 测试替身。独立 `io.ghx.vpn.uitest` 包不申请 INTERNET、不带原生库、不声明 VPN 服务，表单测试不调用真实 provision/start/stop。测试替身和编译期 LambdaMetafactory 占位类不得进入正式 APK；正式包校验扫描全部 DEX。

2.6 重跑全部离线回归，并通过新增 261 项 Cloudflare 网页策略/Activity JVM 替身测试。仅抓取官网 HTML，没有安装 APK 或运行真实 WebView/测速/VPN。2.5 历史设备 UI 测试见旧发行说明，未在本轮重跑；不能以模拟 API 测试宣称实机兼容。

构建缺少原签名密钥即停止，不生成替代密钥。应用仅包含公开证书指纹；测试夹具只包含公开证书和公开的合成加密测试数据，没有生产私钥或用户配置。客户端签名检查不是不可破解的防篡改机制。

## 下载

[2.8 发行版](https://github.com/guhaoxin123/qinglian/releases/tag/v2.8)：
- `qinglian_2.8.apk`
- `qinglian_2.8-source.tgz`

使用原签名覆盖升级，不需卸载或清理数据。历史说明保留于 `RELEASE-*.md`。

## 许可

本仓库（轻连 LitLink）自身代码采用 [MIT + No Capture License (MITNC-1.1)](https://github.com/the-shop/mitnc/tree/v1.1)，全文见 [LICENSE](LICENSE)。许可保留全部文本与数据挖掘权利，且不授权排除方（依据其行为认定）使用。随附的第三方组件保留各自上游许可，见 [构建文档](BUILD-DEPENDENCIES.md) 与 `app/src/main/assets/licenses/`；第三方组件的许可条款优先于本许可。

## 说明

仅供学习与自用，请遵守当地法律法规。本项目不提供任何节点或订阅。
