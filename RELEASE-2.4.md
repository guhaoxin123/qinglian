# 轻连 2.4

## 覆写（34 项）
- 设置 → 覆写，分为常规和 DNS。所有字段支持「不修改」；区分未设置、关闭/0、空值和空列表。各项单独保存，可确认后重置全部覆写。
- 常规：HTTP / Socks / Redirect / TProxy / 混合端口、认证、局域网、IPv6、监听地址、HTTP/TLS 控制接口、CORS Origins / Private Network、Secret、模式、日志级别、Hosts。
- DNS：策略、H3 优先、监听、追加系统 DNS、IPv6、Hosts、增强模式、Name Server / Fallback / Default、FakeIP 过滤器及模式、GeoIP 开关及区域代码、域名 / IPCIDR Fallback、Name Server 策略。
- 列表可逐行输入或输入 JSON 数组；映射可使用「键 = 值」或 JSON 对象。提供端口范围/冲突、DNS 地址、CIDR、CORS 和远程控制鉴权检查。
- Secret 与认证默认隐藏，敏感编辑窗口禁止截图和自动填充；不把输入内容记入应用日志。
- 旧版自定义混合端口及局域网开关按需迁移；打开页面只读取，第一次保存才提交迁移标记。重置只影响覆写和对应旧端口/LAN 值，不清空订阅、节点选择、模式、外观或更新间隔。

## 设置只归类，不删入口
- 首页五类：**外观 / 覆写 / 排除的应用 / 订阅更新 / 关于**。
- 外观保留 Aero、壁纸、语言、主题、动态配色、自定义配色及预览。
- 关于保留内核/应用版本、自动和手动更新、作者主页、反馈邮箱、logcat、启动签名说明及捐赠。
- 订阅更新保留默认间隔及导入格式说明；排除的应用保持独立入口。

## 生效规则与兼容边界
- **保存、恢复不修改、重置都不会启动或重连 VPN。** 在下次手动连接，或其它手动操作触发的配置重载时应用；运行中仍以已载入快照驱动统计和网络检测。
- **「不修改」沿用轻连生成的运行配置，不保证恢复订阅原文。** 默认混合端口 7890、局域网关闭、轻连 FakeIP DNS、随机本机控制端口及密钥。
- 本轮配置和 JNI 覆写使用同一个快照，替换旧会话覆写并核对写回；清理旧持久覆写失败会中止载入，不静默降级。Hosts 显式覆写时替换原 Hosts，而非继续合并。
- 远程或跨域控制接口必须先设置至少 8 位 ASCII Secret；不支持首尾空格。TLS 还需要 HTTP 控制接口，以及原配置中非空的 tls.certificate / tls.private-key；只预检结构，证书有效性及文件可读性仍由内核在手动载入时校验。复杂 YAML TLS 锚点/别名不在预检支持范围。
- 关闭混合端口、启用代理认证或使用不兼容的监听地址，会暂停应用内出口检测/测速，**不改用直连**。控制接口关闭、无 Secret 或不可从 IPv4 回环访问时，连接数量可能不可用；本机流量总量仍通过内核查询。
- DNS「使用内置 DNS」不是关闭 DNS：CMFA 内核会接管其它 DNS 项并追加系统 DNS；其它已保存 DNS 值保留但暂不生效，界面明确标灰。系统 DNS 刷新排除 VPN 网络。
- IPv6 选项只影响内核/DNS。Android VPN 仍是 IPv4-only，没有增加 IPv6 路由或允许 IPv6 绕过。
- Redirect / TProxy 不会代替系统配置透明转发；无 root Android 的相关能力受限，开启可能载入失败。GeoIP 需要相应数据。界面格式检查不等于所有高级内核配置都已验证。
- 保留 2.3 的订阅导入与 ql 转换、统计、更新、签名校验、反馈及日志等功能，不进行数据清理。

## 验证结果与限制
- 新增 **117 项纯 Java 覆写测试**：缺省/空/0、不可变快照、端口冲突、控制鉴权、本机检测门控、DNS/map/JSON、内置 DNS 语义、模式、Hosts 替换和 TLS 结构预检。
- 原离线 JVM 回归全部通过：ParserMore 59、AeroLayout 13851、Config 107、Sub 53、DocumentImport 149、Appearance 20516、Speed（计时相关数量）、Interval 40、Traffic 64、Format 602、Profile 2016、UpdateQl 594、UpdateEdges 97、SessionEdges 505、UriEdges 3708、TunStatus 14、Signature 44、ManagerEdges 34。
- 源码契约检查 **118 + 25 + 31 项**通过。字符串接线检查不能代替运行验证。
- 无网络权限、无 VPN 服务、无原生库的独立测试包通过 **20 项真实 Android SharedPreferences 合成数据测试**和 **18 组覆写/设置分类布局**，覆盖 320/392dp 中文深色及 600dp 英文浅色、1.5 倍字体；查看代表截图。
- **真实编辑弹窗测试在锁屏下等待超时，已停止，不计为通过。** 后续增加锁屏前置检查；实际弹窗交互、旋转恢复、多窗口及全部导航仍未完成端到端验证。
- 核对 bundled libclash 的 JSON schema：34 项字段及 57 个嵌套标签均存在；原生库未变。构建信息为 mihomo v1.19.32 → 本地开发树替换，不能将当前上游源码等同于已安装二进制的完整行为证明。
- **未开启 VPN，未运行生产应用界面、SelfTest 或原生网络测试。** 未验证真实节点、TLS/CORS 服务、系统 DNS 切网、连接态性能和数据通路。
- 正式包为 io.ghx.vpn、versionName 2.4 / versionCode 24，Android 7.0+、arm64；原签名覆盖升级，不卸载、不清除数据。正式 APK 不包含测试桩、测试 Activity 声明或 instrumentation。
- 原签名 SHA-256：`0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951`。签名校验并非不可绕过的防篡改；日志分享前仍须人工检查。
- 源码归档仅含 app、tools、README 和版本文档，不含私钥、令牌、用户配置、工具链、原生二进制或构建输出。

## 下载
- `qinglian_2.4.apk`
- `qinglian_2.4-source.tgz`

## 复现
```sh
sh tools/test-offline.sh
node tools/testsrc/AuditTunContract.js
node tools/testsrc/AuditAeroContract.js
node tools/testsrc/AuditOverrideContract.js
sh tools/build.sh
```

独立测试 APK 在全新构建目录执行 `sh tools/uitest/build.sh`；仅安装 `ui-audit.apk` 后运行：
```sh
am instrument -w -e suite overrides io.ghx.vpn.uitest/io.ghx.vpn.uitest.RenderAudit
# 下项需要解锁；本次未完成，不应把超时当通过
am instrument -w -e suite dialogs io.ghx.vpn.uitest/io.ghx.vpn.uitest.RenderAudit
```

相关上游语义参考：
- https://github.com/MetaCubeX/ClashMetaForAndroid/blob/main/core/src/main/golang/native/config/process.go
- https://github.com/MetaCubeX/ClashMetaForAndroid/blob/main/core/src/main/golang/native/config/override.go
- https://github.com/MetaCubeX/mihomo/blob/v1.19.32/config/config.go
