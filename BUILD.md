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

构建校验依赖 SHA-256，编译 Java 8、D8 minApi24、aapt2 target35，生成独立时间戳目录，并拒绝 APK 超过 10,000,000 字节。无 destructive cleanup。所有 classes*.dex 均打包，测试类与编译期 LambdaMetafactory stub 不打包。

发行版证书 SHA-256：0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951。LittleApp 固定检查包名与证书；自建其它签名必须在自己的构建中调整 CERT，否则启动会被拒绝。此检查不意味着不可破解。

## 测试边界

OfflineTest：合成 URI/Base64/ql/Clash、兼容性拒绝、参数和资源限制、链序列等。NativeConfigTest：加载 JNA/Leaf，leaf_test_config 检查 9 份合成配置（新增 VLESS TCP/TLS/WS/TLS+WS）（含假 TUN fd 的**语法解析**），检查不存在 runtime 的 readiness / shutdown ABI。

test-offline.sh 分别在 OpenJDK 和 Android ART standalone shell 进程运行测试；不安装 APK、不启动 Activity、不调用 leaf_run_with_config_string、不创建网络连接或 VPN。假 fd 不被打开/关闭。原生 config parse 不是 outbound 实例化或连接测试。

未覆盖：安装/真实 UI 生命周期、系统授权/通知、真实节点 TCP/UDP/DNS/断线恢复、网络切换、其它 Android 版本。1.1 重编后的 Leaf ELF LOAD 对齐已为 16384，但没有 16 KiB 真机验证，仍保留 4 KiB 设备限制，连接前检查，不在未验证页大小设备上建立 VPN。仍保留预发布标记，不能把离线 PASS 当作端到端连接通过。

## Little 原生核心重编

1.1 不再使用未修改的上游 .so：对固定 Leaf 0.14.2 提交应用 native/apply-core.py 和 native/overrides/ 中的标准 VLESS 修订，再以最小 feature 集编译 cdylib（opt-level=z、LTO、单 codegen unit、strip）。保留 SS/VMess/VLESS/Trojan/SOCKS5、TLS/WS、TUN；未编译 Reality/QUIC/其它无关 endpoint。

构建定义见 .github/workflows/little-native.yml，只在 little 分支运行，不读取任何仓库 secret，不签名 APK。Rust 1.94.0、Android NDK 27.2.12479018、API 24；checkout/upload action 固定完整 SHA。完整 Cargo.lock 与 netstack-smoltcp 提交已锁定，构建采用 --locked。源码归档会核对 SHA-256；锁定依赖需要网络下载。

VLESS 测试为 native/tests/ 的 13 项内存内合成测试：无 flow 请求头、IPv4/IPv6/domain、错误输入、分片/短读/Pending、响应 addons、EOF、UDP 粘包/分片/边界，不使用真实节点或系统 VPN。构建证据与原生输入哈希见 native/evidence/ 和 native/provenance.json。

已固定主要源码、工具版本与依赖，但 CI 系统镜像/apt 仍不是完全封存环境，未做两次独立逐字节重建比对；不宣称完全可复现或端到端联网验证。
