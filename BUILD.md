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

OfflineTest：合成 URI/Base64/ql/Clash、兼容性拒绝、参数和资源限制、链序列等。NativeConfigTest：加载 JNA/Leaf，leaf_test_config 检查 5 份合成配置（含假 TUN fd 的**语法解析**），检查不存在 runtime 的 readiness / shutdown ABI。

test-offline.sh 分别在 OpenJDK 和 Android ART standalone shell 进程运行测试；不安装 APK、不启动 Activity、不调用 leaf_run_with_config_string、不创建网络连接或 VPN。假 fd 不被打开/关闭。原生 config parse 不是 outbound 实例化或连接测试。

未覆盖：安装/真实 UI 生命周期、系统授权/通知、真实节点 TCP/UDP/DNS/断线恢复、网络切换、其它 Android 版本。Leaf ELF LOAD 对齐为 4096，当前明确不支持 16 KiB 页大小设备，连接前会拒绝，不建立 VPN。首版必须保留预发布标记，不能把离线 PASS 当作端到端连接通过。
