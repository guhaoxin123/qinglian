# 轻连 2.6 / LitLink 2.6

## 本次改动

- 首页「Cloudflare 测速」→「开始」：确认流量/隐私提示后，在应用内的系统 WebView 打开 https://speed.cloudflare.com/，不再调用旧的 15 秒原生下载测速。旧 SpeedTest 类只保留用于历史回归，不再由首页入口调用。
- 页面带返回、停止、重新打开按钮。离开/暂停时停止加载、阻断后续 WebView/Service Worker 网络请求并销毁页面；返回和状态恢复不自动重新测速，需手动确认打开。没有后台测速任务。
- 中文和 English 文案保留；非导出 Activity、固定首页 URL、不读取 Intent URL。仅允许 Cloudflare 测速站点顶层导航；网页 HTTP 资源限 Cloudflare 域及 static.cloudflareinsights.com。Turnstile 子框架可加载，但不自动处理验证码。
- 不忽略 TLS 错误；禁止混合 HTTP、文件/content 访问、JS 原生桥、文件选择/下载、定位/音视频权限和外部应用跳转。API 26+ 启用 WebView 安全浏览。不新增权限或原生依赖。
- 保留原签名、订阅、Age、壁纸、覆写、IKEv2、更新及原有 VPN 代码。构建口令改为环境变量，不写入新源码包；不换签名钥匙。

## 网络、隐私与流量边界

这是第三方网页，不是当前节点的强制代理测速。轻连代理 VPN 排除应用自身 UID；系统 IKEv2、其它 VPN、系统代理等也可能改变出口，请核对网页显示的 IP。没有为 WebView 配置选中节点代理，也不会为测速开启/停止 VPN。

打开后网页可能立即测试，Cloudflare 会接收连接 IP、测量信息等；[官网](https://speed.cloudflare.com/)提示一次测试可消耗约 200 MB。此数字不是本应用强制上限；网页脚本、测试规模和停留时的流量由 Cloudflare 控制。HTTP 资源过滤不是所有 WebRTC/重定向等流量的防火墙，网页可能使用 WebRTC 测量丢包。第一方 WebView cookies/DOM 存储由系统组件保存；不声称无痕浏览。离开时关闭页面不等于已在传输的字节瞬时消失。

使用系统 Android System WebView；官方站点、验证码、系统组件版本、网络和设备差异可能影响可用性。页面失败时请手动重试或更新系统 WebView；没有绕过证书校验、切换测速源或悄悄开启 VPN。

## 本轮验证

- 设备端 aapt2 / javac / D8 / apksigner 构建成功；包名 io.ghx.vpn，versionCode 26，versionName 2.6，Android 7.0+ / arm64。
- 新增 261 项 Cloudflare URL 策略与真实 Activity 代码的 JVM 替身测试：模拟 API 24/25/26/31/35，设置、TLS/错误、导航、权限、子框架、Service Worker、暂停/停止/恢复、旧回调、缺失 WebView、渲染器退出等。替身不启动真实 WebView、网络或 VPN。
- 原有离线回归全部通过：连接互斥 219、覆写 117、配置 107、订阅 53、导入 149、旧原生测速算法 241、流量 64、更新 594+97、签名 44、IKEv2 后端 151、真实 age 密码学 47、CCTV 独立向量 25，以及解析/布局/外观/调度等。完整输出见 verification/2.6/tests.txt。
- 源码静态契约 118 + 39 + 33 项通过。最终附件审计检查源码与构建输入、APK 内容/全部 DEX、原生库不变、原签名、无测试替身和已知凭据；保留旧发行版与 Little 通道。
- 只读取官方页面 HTML（HTTP 200），没有执行其脚本或按 Start。**未安装本 APK，未验证实际 WebView 渲染/站点交互/验证码/测速准确性；未执行真实 VPN/TUN/节点/系统 IKEv2/安装升级测试。** API 分支模拟不等于这些设备上的实机结果。2.5 的历史设备 UI 测试未在本轮重跑。

## 发行附件

- qinglian_2.6.apk：28,509,505 字节（约 28.51 MB）
- APK SHA-256：d96a6936ed7b550ab37f1361df3d7c4b9c25478fce1fe802fab50b0db1e77acd
- 原签名证书 SHA-256：0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951
- qinglian_2.6-source.tgz：本次源码、固定 Java 依赖、测试与文字证据；不含原生完整源码、SDK/JDK、私钥或用户配置。未证明整包逐字节可复现。
- SHA256SUMS.txt：安装包和源码包校验值。

这是标准版，15 MB 上限仅适用于独立 Little；Little 1.5 仍为 8,246,584 字节且独立保留。

## English

The home speed button now opens Cloudflare’s official speed page in an in-app system WebView after a data/privacy confirmation, replacing the native 15-second benchmark. Back/Stop closes the page; returning never automatically restarts tests. TLS failures are not bypassed. No JS bridge, file access, downloads, external-app navigation or web permissions are granted.

The page uses the app’s networking and is **not forced through the selected node**. The proxy VPN excludes this app; system IKEv2, other VPNs or system proxies may affect routing. Check the IP displayed by the site. Cloudflare receives the connection IP and measurements. Its stated roughly 200 MB is not an app-enforced traffic limit; the site controls the test. HTTP filtering is not a complete WebRTC/redirect firewall. First-party WebView storage may persist.

Build/signature checks, existing offline regressions and 261 new JVM-double Activity/policy assertions passed. Only the official HTML was fetched; no actual WebView, speed test, VPN, installation or upgrade was exercised. Real-device compatibility and site behavior remain unverified. Original signing identity and English UI are retained, with no native dependency changes. Standard 2.6 is separate from Little 1.5; historical releases remain available.
