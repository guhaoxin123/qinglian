# 轻连 2.7 / LitLink 2.7

## 本次改动：更新下载支持镜像源

- **设置 → 应用更新**的检查与下载现在会先用 GitHub 直连；直连不可用（连接失败、超时、HTTP 错误、字节数不符或摘要不符）时，按固定顺序改用镜像线路，最多三条线路各试一次。任何一条线路成功并通过校验即结束，不会并行下载。
- 镜像只有两个，均为公开的 GitHub 前缀代理：`https://ghfast.top/`、`https://gh-proxy.com/`。发行元数据（GitHub API）直连失败时可用 `https://cdn.gh-proxy.com/` 前缀代理兜底。
- **镜像只改变传输线路，不改变信任。** 首跳地址必须严格等于发行版给出的规范资产地址，或等于「镜像前缀 + 该规范地址」；后续每一跳必须是 HTTPS、端口 443 或默认、不带用户信息、不带片段。下载字节必须与 GitHub 元数据里的 SHA-256 和大小完全一致，再经 `SignatureGuard` 核对包名、versionCode 递增和原签名，最后仍由你在系统安装确认界面点安装。
- 增量为：镜像挂了就跳过并继续下一个来源，不会因此降低校验强度，也不会回退到 HTTP 或第三方自建地址。全部来源都失败时报错，不安装任何东西。
- 保留 2.6 的应用内 Cloudflare 测速页面、订阅、Age、壁纸、覆写、IKEv2、原有 VPN 代码与中文 / English 文案。无新增权限、无新增原生依赖、不换签名钥匙、构建口令仍只从环境变量读取。
- 版本号 versionCode 27，versionName 2.7。

## 网络、隐私与边界

- 更新请求由本应用自身 UID 发出，**不走所选代理节点**；GitHub、镜像和 CDN 都能看到你的直连 IP。镜像运营者还能看到你访问的资产路径。无法接受时，可断网/关掉自动检查，手动从浏览器下载并在系统里核对摘要。
- 镜像可能较慢、限速或返回错误页面。这些情况只会让本次更新失败或切换到下一条线路，不会安装未通过校验的文件。
- 检查最多 200 条发行记录、单包最大 15,000,000 字节（标准版实际远小于此，此上限沿用统一策略）、45 / 300 秒超时；元数据不完整或超出边界即拒绝。
- 代理前缀只用于 GitHub 域名路径，不做通用代理；不代理订阅、节点或任何其它 URL。

## 本轮验证

- 设备端 aapt2 / javac / D8 / apksigner 构建成功；包名 io.ghx.vpn，versionCode 27，versionName 2.7，Android 7.0+ / arm64，签名证书仍为 `0a9a6adf…eec951`。
- 新增 37 项镜像策略审计（AuditUpdateMirror）：来源顺序、镜像前缀拼接、首跳精确匹配、明文/端口/用户信息/查询串/片段拒绝、API 前缀代理只允许两种形式、可信主机白名单。纯策略，不开 socket。
- 原有离线回归全部通过：更新 594 + 97、连接互斥 219、覆写 117、配置 107、订阅 53、导入 149、流量 64、调度 505、签名 44、IKEv2 后端 151、age 密码学 47、CCTV 25、Cloudflare 测速策略 261，以及解析/布局/外观等。完整输出见 verification/2.7/tests.txt。
- **未安装本 APK，未执行真实镜像下载或真实设备升级测试。** 镜像可用性只在 2026-12-10/11 对该手机实测过一次（见 RELEASE 记录与源包内说明）；今天仍可用不代表以后可用。

## 发行附件

- qinglian_2.7.apk
- qinglian_2.7-source.tgz：源码、固定 Java 依赖、测试与文字证据；不含原生完整源码、SDK/JDK、私钥或用户配置。未证明整包逐字节可复现。
- SHA256SUMS.txt：安装包和源码包校验值。

这是标准版；15 MB 上限只适用于独立 Little。

## English

Update checks and downloads try GitHub directly first and fall back to two fixed public prefix mirrors (`ghfast.top`, `gh-proxy.com`) only when the direct route fails; GitHub API metadata may fall back to `cdn.gh-proxy.com`. A mirror changes transport only: the first request must be exactly the canonical asset or a mirror prefix of it, every later hop must be clean HTTPS on port 443, and the bytes must match the GitHub digest before the package name, increasing versionCode and original signature are checked and you confirm installation in the system installer. All mirrors failing means no install. The updater does not use your proxy node, so GitHub, the mirrors and the CDN see your direct IP. No new permissions, native code or signing changes.
