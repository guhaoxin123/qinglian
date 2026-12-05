# 设备端构建与离线检查

源码包含应用 Java/资源、固定 Java/native 输入、构建工具源码和离线测试；不包含签名私钥或 Android/JDK 工具链。无 Gradle/Compose/WebView。

## 工具链

以 shell 用户在全新的 /data/local/tmp 子目录操作（如 adb shell / Shizuku），非 root。默认 TC=/data/local/tmp/tc：

- aapt2、android.jar（含 API 35）、d8.jar、apksigner.jar。
- jvm/java-17-openjdk/bin 下的 javac/java 与 JDK lib/lib/server；附加动态库在 tc/lib。
- toybox 的 sh、tar、unzip、cp、date、wc。

本次已用工具哈希：

| 文件 | SHA-256 |
|---|---|
| android.jar | 4566663c3876e022b4fa4ced8c8697c4ab1688267f090114fd92d027b32e619b |
| aapt2 | 6d68696ee55e5f6946e3aab9cf1fc4cdd2e44a841ca78f2189943d542cb638e2 |
| d8.jar | a26ee56252adcff6752c379ae255a0ad538ebec60189e078ec6855487107637d |
| apksigner.jar | 2defad215d7ff52968a409cde528cdaef7918b115e276b8e3378ca7a178e4180 |

这些是既有工具输入的核验值，不是独立来源证明。打包 DEFLATE=9，resources.arsc stored/4-byte aligned，原生库压缩并由 Android 解压。

## 构建

设置 KEYSTORE、KEYSTORE_PASSWORD 环境变量（不要把私钥/密码写进源码或发行包）后：

```sh
sh tools/build.sh
# 将上一步输出的 build-* 绝对路径传入：
sh tools/test-offline.sh /data/local/tmp/your-build/qinglian-little/build-TIMESTAMP-PID
```

构建校验依赖 SHA-256，编译 Java 8、D8 minApi24、aapt2 target35，生成独立时间戳目录，并拒绝 APK 超过 15,000,000 字节。无 destructive cleanup。所有 classes*.dex 均打包，测试类与编译期 LambdaMetafactory stub 不打包。

发行版证书 SHA-256：0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951。LittleApp 固定检查包名与证书；自建其它签名必须在自己的构建中调整 CERT，否则启动会被拒绝。此检查不意味着不可破解。

## 测试边界

OfflineTest：合成 URI/Base64/ql/Clash/Surfboard、中英界面映射、严格参数类型/别名、权限与资源边界。NativeConfigTest：JNA/Leaf/协议库加载，11 份 Leaf 配置语法解析（含受限检测入口）、8 份扩展协议构造器、2 份原生权限拒绝，以及不存在 runtime 的 readiness / shutdown ABI。

SubscriptionUpdateTest：110 项合成迁移、默认设置、间隔/时钟回退、过期结果、删除/手动更新冲突、失败保留、选择不自动替代、双语、HTTP 重定向/限额/取消/超时与真实 localhost HTTP 检查，在 OpenJDK 与 Android ART 各执行一次。AndroidStateTest：50 项 ART-only 原子文件保存/回滚/旧备份恢复、主线程写入与 JobInfo 构造检查，使用新建的虚构目录，不调度真实任务。

test-offline.sh 分别在 OpenJDK 与 Android ART standalone shell 进程运行，不安装 APK、不启动 Activity/系统 VPN、不连接真实节点。下载检查只访问 localhost，不访问用户订阅。1.4 的 DiagnosticNativeTest 显式在测试进程启动无 TUN 的 Leaf，仅向 localhost 虚构 SOCKS 节点转发并关闭；固定外部域名仅作为请求字段，mock 不解析或连接它们。NativeConfigTest 的扩展协议构造器仅创建后立即关闭，不建立出站连接；假 TUN fd 只做语法检查，不打开/关闭。

ProtocolNetworkTest 是额外显式执行的测试工具，不打包进 APK：读取本机私有测试目录中的前两份订阅，经应用相同的协议库及随机鉴权 loopback 桥接发出固定 example.com:443 HTTPS HEAD 与 1.1.1.1:53 DNS 请求；HTTPS 目标仍严格校验证书。需要 --allow-node-requested-insecure 参数，仅准许节点要求的例外；不修改应用设置、不启动 TUN/VPN，只输出协议/序号/结果。未经用户授权不执行；结果不能替代系统 VPN 端到端测试。

未覆盖：安装/真实 UI 生命周期、JobScheduler 调度/停止/重启恢复/Doze 与厂商后台限制、系统授权/通知、TUN 端到端、真实节点断线恢复、网络切换、其它 Android 版本。独立协议桥接真实节点测试结果见 RELEASE-1.2.md，不代表系统 VPN 已验证。1.1 重编后的 Leaf ELF LOAD 对齐已为 16384，但没有 16 KiB 真机验证，仍保留 4 KiB 设备限制，连接前检查，不在未验证页大小设备上建立 VPN。仍保留预发布标记，不能把离线 PASS 当作端到端连接通过。

## Little 原生核心重编

1.1 不再使用未修改的上游 .so：对固定 Leaf 0.14.2 提交应用 native/apply-core.py 和 native/overrides/ 中的标准 VLESS 修订，再以最小 feature 集编译 cdylib（opt-level=z、LTO、单 codegen unit、strip）。保留 SS/VMess/VLESS/Trojan/SOCKS5、TLS/WS、TUN；未编译 Reality/QUIC/其它无关 endpoint。

构建定义见 .github/workflows/little-native.yml，只在 little 分支运行，不读取任何仓库 secret，不签名 APK。Rust 1.94.0、Android NDK 27.2.12479018、API 24；checkout/upload action 固定完整 SHA。完整 Cargo.lock 与 netstack-smoltcp 提交已锁定，构建采用 --locked。源码归档会核对 SHA-256；工作流默认联网获取锁定依赖，发行源码另附 Cargo 锁中 385 个依赖的校验后归档分卷（见 third_party/README.md），便于检查、修改或手动导入构建缓存。

VLESS 测试为 native/tests/ 的 13 项内存内合成测试：无 flow 请求头、IPv4/IPv6/domain、错误输入、分片/短读/Pending、响应 addons、EOF、UDP 粘包/分片/边界，不使用真实节点或系统 VPN。构建证据与原生输入哈希见 native/evidence/ 和 native/provenance.json。

## Little 1.2 扩展核心重编

新增 `native/protocol/prepare.py` 将固定 Mihomo 提交与本仓库桥接代码组合为受限包，见 `native/protocol/README.md`。工作流 `.github/workflows/little-protocol.yml` 使用 Go 1.26.0 / NDK 27.2.12479018 / API 24 构建 Android arm64 c-shared，执行普通与 race 本地 TCP/UDP/TLS 回环测试。固定上游归档、Go 模块锁、55 个依赖模块对应源码、各模块许可及 CI 证据均随源码提供；最终 libprotocol.so SHA-256 见 third_party/checksums.json。此版本组合分发遵守 GPLv3。

已固定主要源码、工具版本与依赖，但 CI 系统镜像/apt 仍不是完全封存环境，未做两次独立逐字节重建比对；不宣称完全可复现或系统 VPN 端到端验证。

## Little 1.3 后台订阅更新

仅 Java/manifest/UI 与测试改动，Leaf、协议桥接和所有固定依赖及签名 pin 与 1.2 字节一致。新增 RECEIVE_BOOT_COMPLETED 仅满足持久化 JobScheduler 要求；没有开机 VPN receiver。SubscriptionJob 由 BIND_JOB_SERVICE 系统签名权限保护，运行于 UI 进程；:vpn 仍独立，不在 JobService 中调用。JobInfo extras 仅记录间隔、网络偏好、schema，URL 保存在应用私有配置中。实际后台执行仍需安装后验证，不能将 JobInfo 构造测试写成系统任务已通过。

## Little 1.4 应用排除与节点检测

新增 `AppExclusions` / `AppBypassDialog`，本机保存包名，使用 Android VpnService.Builder.addDisallowedApplication；旧配置没有该字段时不额外排除。上限 500，严格包名校验，配置摘要在 VPN 授权返回与服务启动时再次核对，防止旧请求套用新策略；无效保存通过 AtomicFile 快照回滚。`QUERY_ALL_PACKAGES` 只供选择器使用，不采集或上传清单。

Little 自身 UID 固定排除；`Diagnostics` 先以 32 字节随机挑战验证 loopback 服务的 HMAC-SHA256 证明，再发送每会话 256 位随机凭据完成 RFC1929 鉴权，避免预留端口重绑定间隙被抢占时泄露密码。Leaf `inbound-socks` 在 Little feature 下替换成固定域名/443/TCP 的私有实现，不接受 SOCKS4、无认证或 UDP；仅绑定 127.0.0.1。显式 inboundTag 路由优先指向 proxy；Java 在该流上建立严格校验主机名的 TLS，不使用系统代理/默认路由回退、不跟随重定向。Java/原生两侧限制目标；每次鉴权限时 5 秒、同时最多 16 个。

Feature14Test：98 项合成配置迁移/排除上限和摘要、双语、IP 字面量、HTTP framing/响应边界、真实 loopback 双向鉴权与取消/超时测试，OpenJDK 和 ART 各一次。DiagnosticNativeTest：每种运行时各 19 项 Java→Rust 鉴权/三个固定目标/错误会话/UDP和任意目标拒绝、明确路由到本地 mock、TLS 明文降级拒绝与核心关闭。前述 538+110 项和 50 项 ART 状态回归仍保留。

CI 对生产 Leaf crate 执行 6 项 `little_diagnostics` 合成测试，并重跑 13 项标准 VLESS codec 测试。新 Leaf 3,190,224 字节，SHA256 `f9e7d81d78d8092b4b9beac0b6f0c61c1fe866460a92a3c93a53500d4d900cb0`，锁与协议库/JNA/SnakeYAML 未变。证据见 `native/evidence/1.4/` 和 `verification/1.4/`，旧原生证据和 `provenance-1.1.json` 保留。

本次没有安装 APK、读取真实应用清单、启动系统 VPN/真实订阅任务或访问真实测速/IP 服务，未验证系统分应用路由、UI 生命周期和端到端公网测速。上述 PASS 不等于这些场景已通过；版本继续标记预发布。


## Little 1.5 应用更新

仅 Java/manifest/UI 与测试变化，五个固定二进制输入与 1.4 完全一致。新增 REQUEST_INSTALL_PACKAGES 和非导出、只读 grant-only provider；没有外部存储写入权限、安装服务或自启动 VPN。原包名及签名 pin 保留。

Update15Test 在 JVM / ART 各 121 项：Little 标签/资产/数值版本、预发布隔离、分页扫描边界、15 MB/JSON/下载限额、严格 HTTPS 起源、重定向、长度/摘要、取消/超时及英文映射。UpdateCacheTest 各 77 项：独立虚构缓存的恢复、哈希、不可变文件、保留/安装租约、路径及符号链接。UpdateProviderTest 在 ART 33 项：只读描述符、查询及无效 URI/写入/路径/符号链接拒绝，不注册 provider 或授予真实 URI。UpdateSignatureTest 为 JVM 44 项：真实公开证书及虚构 PackageManager，模拟 API24/27/28/35，校验包名、版本和签名。不宣称真实 PackageManager/安装器通过。

原有每环境 538+110+98+19 项、11+8 份原生构造及 2 项严格拒绝、50 项 ART 状态回归均通过；日志见 verification/1.5/。没有安装/升级 APK、打开 UI、启动真实 VPN 或连接真实节点。

UpdatePublicProbe 是需显式 --public-github-download 参数的独立公网传输工具，默认离线脚本仅编译、不运行。此次尝试中 ART 进程被系统结束（137），备用 JDK 缺少信任根（trustAnchors）；**公网端到端应用更新未验证成功**，没有降低 TLS 安全要求。发布资产的独立公开下载哈希核验不等于应用内更新/安装 UI 通过。
