# 轻连 Little 1.5 · 应用自动检查更新（预发布）

独立包名 **io.ql.little**，versionCode **6**。保留中文 / English / 跟随系统，沿用原签名，不替换标准版，不修改原有 VPN、节点或订阅设置。

## 下载

- **APK：8,246,584 字节，约 8.25 MB / 7.86 MiB**，低于 15,000,000 字节上限。
- qinglian-little_1.5-arm64.apk：arm64-v8a、Android 7+、4 KiB 内存页设备，核心内置。
- qinglian-little_1.5-source.tgz：应用、固定依赖对应源码、许可、构建工具和验证证据；源码体积不受 APK 上限约束。
- 标签 little-v1.5，源码分支 little，附件另有 SHA256SUMS.txt。

## 新增：Little 应用更新

**设置 → 应用更新**，默认开启“自动检查 Little 更新”。主界面回到前台时检查距上次尝试是否已满 24 小时；可关闭自动检查，随时手动检查。没有精确定时或后台检查任务。

1. 只查询本仓库 little-v* 和对应 Little APK，包含预发布；排除标准版，不使用 /releases/latest。
2. 发现新版提示查看，**不会自动下载或静默安装**。确认下载后显示进度，可取消；离开页面取消未完成工作。
3. 核对大小、SHA-256、io.ql.little 包名、versionCode/版本递增及原签名。下载/校验失败不安装，不回退其它通道或 HTTP。
4. 每次安装前重新校验，再打开 Android 系统安装确认。Android 8+ 如需“允许此来源”，由你授权；返回后仍需再次点安装。缓存恢复不会自动打开安装器。

应用私有缓存及只读临时 URI，拒绝路径穿越/符号链接/写入；缓存保留与安装租约避免并发删除。新增 REQUEST_INSTALL_PACKAGES 仅用于手动确认后的系统安装，不含安装服务、远程执行或自动启动 VPN。

**网络与隐私：**Little 自身 UID 固定排除 VPN，更新直连公开 GitHub API/CDN，不走所选节点；GitHub/CDN 可能看到直连 IP，无法访问时更新可能失败。无 token、订阅或节点信息上传，不降低 HTTPS 校验。检查最多 200 条发行记录/45 秒；单包最多 15,000,000 字节/300 秒。元数据不完整或超出扫描边界时拒绝更新。下载可能消耗移动流量。

应用更新与订阅自动更新互相独立；后者仍默认关闭，原周期和网络设置不变。

## 保留功能与验证

保留 1.4 的应用排除、节点下载测速/出口 IP，1.3 订阅自动更新及既有协议范围。Leaf、协议核心、JNA、SnakeYAML 五个固定二进制输入与 1.4 一致。

- JVM / Android ART 各 **121 项更新策略/合成 HTTPS + 77 项缓存断言通过**。
- **33 项 ART provider** 只读/URI/路径/符号链接检查通过，不注册真实 provider 或授予 URI。
- **44 项签名断言**通过：公开真实证书，虚构 PackageManager，模拟 API24/27/28/35；不代表真实安装器通过。
- 原有每环境 **538 + 110 + 98 + 19** 项回归、11 份 Leaf/8 份协议构造、2 项严格拒绝及 **50 项 ART 状态断言**通过。
- 发布前核验包名/版本、体积、原 v2/v3 签名、构建输入、APK 内容、源码归档和敏感信息。

**未安装/升级 APK，未启动 Activity、系统 VPN/TUN、真实订阅任务或连接真实节点。** 独立公网更新探针未成功：ART 进程被系统结束（137），备用 JDK 缺少信任根（trustAnchors）。没有放宽 TLS；应用内公网检查/下载、权限返回、安装 UI、厂商生命周期和真实升级仍待验证。继续标记预发布；独立公开发行附件下载哈希验证不等于应用内端到端更新成功。

[验证清单](https://github.com/guhaoxin123/qinglian/blob/little-v1.5/VERIFICATION-1.5.json) · [说明](https://github.com/guhaoxin123/qinglian/blob/little-v1.5/README.md) · [构建](https://github.com/guhaoxin123/qinglian/blob/little-v1.5/BUILD.md)

## SHA-256 与发行隔离

APK：823eb925cea05b7ff994fbd6108edadf4a8ada7d863018531698928adc48a74b

签名证书：0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951

源码哈希见 SHA256SUMS.txt。GPLv3 组合分发，保留依赖原许可和对应源码；不含签名私钥、token、用户订阅或节点凭据。仅更新 little 分支、新增 little-v1.5 预发布，make_latest=false。保留标准版 main/v2.5/latest 及 Little 1.0–1.4 标签、说明和资产，不原地换包，不操作用户已安装应用。

## English summary

Adds default-on foreground Little update checks, at most once per 24 hours, plus a switch and manual checks. Uses only the Little channel, including prereleases. Downloads require confirmation and verify size, SHA-256, package, increasing versions and the original signer. Android installation always requires user action; no silent installation, automatic APK download or VPN startup. Updates go directly to public GitHub through the system network and may expose the direct IP. APK: 8.25 MB, original identity and bilingual UI retained. Synthetic JVM/ART/provider/signature regressions passed. The standalone public updater probe did not complete; real app UI, network update and installation remain unverified. This remains a prerelease.
