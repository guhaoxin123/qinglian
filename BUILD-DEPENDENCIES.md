# 依赖、许可与构建输入

## 范围

本仓库包含轻连 Java/UI 源码、固定版本 Java 依赖与测试；不包含原签名私钥、Android/JDK 工具链或四项原生库的完整构建输入。可复跑下述 Java/隔离测试与 APK 组装步骤，但未证明整包逐字节可复现。生产 APK 只能使用原签名；换钥会被启动校验拒绝。

## 新增/引入的第三方代码

| 组件 | 固定版本/来源 | 用途与许可 |
|---|---|---|
| Jagged | [0.3.2，commit 255f0674a3281810a9dfc2b38a4bd2660013efdd](https://github.com/exceptionfactory/jagged/tree/255f0674a3281810a9dfc2b38a4bd2660013efdd) | age v1；Apache-2.0 |
| Bouncy Castle | org.bouncycastle:bcprov-jdk18on:1.83 | 私有密码算法 Provider；Bouncy Castle 许可见下方 |
| JarJar Assembly | com.eed3si9n.jarjar:jarjar-assembly:1.18.1 | 仅构建期包重定位；Apache-2.0，包含 ASM 9.10.1（BSD-3-Clause） |
| C2SP/CCTV | [commit b88c4b206254ac543df240097e0f1fcc6a664821](https://github.com/C2SP/CCTV/tree/b88c4b206254ac543df240097e0f1fcc6a664821/age/testdata) | 25 个独立公开 age 测试向量；0BSD，仅测试 |
| Android L2TP Client | [commit 82dcfb4ea7d0ee776001c62cdb6a7618ff4f4842](https://github.com/danlehmann/android-l2tp-client/tree/82dcfb4ea7d0ee776001c62cdb6a7618ff4f4842) | 13 个核心参考文件；Apache-2.0，未集成且不打包 |

Jagged 的 api/bech32/framework/x25519 共 103 个生产 Java 文件与上述提交逐文件一致。轻连适配位于自己的 AgeDecrypt 类，不修改上游文件。没有引入口令/scrypt 或 SSH 模块。CCTV 的文件名、git blob 与 SHA-256 记录在 tools/testsrc/fixtures/age-cctv-manifest.json；其中的密钥仅为公开测试向量，不是用户或签名凭据。

许可文件：

- app/src/main/assets/licenses/Jagged-Apache-2.0.txt
- app/src/main/assets/licenses/Bouncy-Castle-LICENSE.txt
- app/src/main/assets/licenses/L2TP-Apache-2.0.txt
- tools/licenses/JarJar-Apache-2.0.txt（核对 [上游 v1.18.1 LICENSE](https://github.com/eed3si9n/jarjar-abrams/blob/v1.18.1/jarjar/LICENSE)）
- tools/licenses/ASM-BSD-3-Clause.txt（核对 ASM 9.10.1 sources.jar 中 Opcodes.java 版权头）
- tools/testsrc/fixtures/age-cctv-LICENSE.txt

### 固定二进制输入

源码包包含以下两项 JAR，构建前 prepare-crypto.sh 强制核对 SHA-256：

- app/libs/bcprov-jdk18on-1.83.jar，8492458 字节，SHA-256：
  82cf3a2af766c3bc874f6d36b9f20a8b99a8f09762dc776e8a227a45d8daaafb
  [Maven Central](https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk18on/1.83/bcprov-jdk18on-1.83.jar)
- tools/lib/jarjar-assembly-1.18.1.jar，328248 字节，SHA-256：
  0315ca7f439f23b9e099170407c89fd4e06c1a1785669c4125bf501cc5d87fb0
  [Maven Central](https://repo.maven.apache.org/maven2/com/eed3si9n/jarjar/jarjar-assembly/1.18.1/jarjar-assembly-1.18.1.jar)

JarForAndroid 仅提取 BC 根目录 Java 8 class（4584 个），排除 META-INF、多版本覆盖类和 module-info；JarJar 将 org.bouncycastle.** 重定位至 io.ghx.vpn.crypto.bc.**。使用显式私有 Provider 对象，不注册/替换全局 Provider，避免 Android 自带 BC 遮蔽。许可证单独随 APK assets 保留。JarJar/ASM 不进入正式 APK。

编译期 java.lang.invoke.LambdaMetafactory 占位类只供 javac 链接，不能进入 D8 输入或 APK。所有测试替身都留在 tools 下；正式构建不编译 tools/testsrc、tools/uitest 或 L2TP 目录。

## 设备端构建

现有脚本期望以下目录（arm64，shell 用户，无 root）：

- /data/local/tmp/tc：aapt2、android.jar（含 API 35）、d8.jar、apksigner.jar。
- /data/local/tmp/tc/jvm/java-17-openjdk：OpenJDK 17；动态库在该 JDK 的 lib/lib/server 与 tc/lib。
- /sdcard/llb/libs/arm64-v8a：libbridge.so、libclash.so、libc++_shared.so、liblkengine.so。
- /data/local/tmp/tc/litlink.jks：本地原签名密钥，不在源码/发行包中。

将源码解压到一个全新的 /data/local/tmp 子目录，以 adb shell 或等价 shell 用户运行：

```sh
sh tools/test-offline.sh
KEYSTORE_PASSWORD='<原密钥口令，仅本机输入>' sh tools/build.sh
```

有 Node 的环境另运行（只查源码，不启动应用）：

```sh
node tools/testsrc/AuditTunContract.js
node tools/testsrc/AuditAeroContract.js
node tools/testsrc/AuditOverrideContract.js
```

构建创建独立时间戳输出目录；latest-apk.txt 指向本次成功包。打包所有 classes*.dex，不只 classes.dex。四项原生库缺一即失败，缺原签名密钥即停止，不生成新密钥。发布前还需校验 APK 的版本/包名/签名、全部 DEX 无测试替身/未集成 L2TP、四项原生库与 2.4 一致、源码压缩包逐文件一致且无用户数据/凭据。

### 本轮工具链与原生输入 SHA-256

这些是本机既有输入的核对值，不是它们的独立来源或可复现构建证明：

```text
android.jar       4566663c3876e022b4fa4ced8c8697c4ab1688267f090114fd92d027b32e619b
aapt2             6d68696ee55e5f6946e3aab9cf1fc4cdd2e44a841ca78f2189943d542cb638e2
d8.jar            a26ee56252adcff6752c379ae255a0ad538ebec60189e078ec6855487107637d
apksigner.jar     2defad215d7ff52968a409cde528cdaef7918b115e276b8e3378ca7a178e4180
libbridge.so      419a520761e780e9e5d7370b1654303071a7fb068b6e378ca67175325148a4c5
libclash.so       ec2bfe0c55e424c0a9b1dda50fe0f21350d0493b9d25160ce1b8a88a1c41795f
libc++_shared.so  4397241b4bd20a8e579bfb41d21107857e12985f6a01ca0c2a5f83380d1270b4
liblkengine.so    7ba28feff9953dbb0bed61c29e433d9e47f38bb35f038d696512896a8144c317
```

原签名证书 SHA-256：0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951。

## 无 VPN 的隔离设备测试

使用新源码目录，避免覆盖已有 uitest-build：

```sh
KEYSTORE_PASSWORD='<原密钥口令，仅本机输入>' AUDIT_MANIFEST="$PWD/tools/uitest/AndroidManifest-ikev2.xml" sh tools/uitest/build.sh
pm install -r "$PWD/uitest-build/ui-audit.apk"
am instrument -w -e suite dialogs io.ghx.vpn.uitest/io.ghx.vpn.uitest.Ikev2Audit
am instrument -w -e suite dialogs io.ghx.vpn.uitest/io.ghx.vpn.uitest.RenderAudit
```

RenderAudit 其它 suite：effects、wallpaper、phone、tablet、scaled、subscriptions、crypto、overrides。只在独立测试包中创建合成数据；没有 INTERNET 权限、原生库或 VPN 服务。IKE 表单检查不调用真实 provision/start/stop。上述设备 UI 检查属于 2.5 历史验证（API 31），2.6 未重跑；JVM 的 API 分支模拟不等于那些设备上的运行测试。

需检查 instrumentation 的文本是否 PASS，不能仅依赖 shell 返回码 0。弹窗测试要求设备解锁；锁屏超时不计通过。不要运行生产 SelfTest、MainActivity 生命周期或真实连接来替代隔离测试。

测试数量和未验证范围见 RELEASE-2.5.md。

## 2.7 增量

更新检查/下载新增固定镜像线路（`ghfast.top`、`gh-proxy.com`，元数据 `cdn.gh-proxy.com`）：直连优先，失败才按顺序回落；首跳必须精确等于规范资产地址或镜像前缀，后续跳转限 HTTPS/443/无 userinfo/无片段，字节仍须匹配 GitHub 摘要与原签名。新增 37 项镜像策略审计（AuditUpdateMirror），离线套件新增编译/运行条目。verification/2.7 收录本轮构建、签名、badging、工具链哈希、离线测试和静态契约输出。

## 2.6 增量

只使用系统 WebView，不新增第三方 Java/native 依赖。新增 SpeedWebActivity / SpeedWebPolicy 和 261 项 JVM 替身测试（test-offline.sh 最后一组）；测试类在 tools/testsrc/web-stubs，绝不能打入生产包。Cloudflare 页面会变化，源码限制不是网络防火墙或流量配额。

构建脚本通过 KEYSTORE（默认原路径）和 KEYSTORE_PASSWORD 环境变量签名；新源码不含口令，不生成替代密钥。app/tools 与最终构建输入逐文件核对；verification/2.6 收录本轮构建、签名、badging、工具链哈希、离线测试和静态契约输出。历史 2.5 设备 UI 检查不代表 2.6 已实测。详见 RELEASE-2.6.md。

## 项目许可

轻连 LitLink 自身代码采用 MIT + No Capture License (MITNC-1.1)，全文见仓库根 LICENSE 与 app/src/main/assets/licenses/MITNC-1.1.txt。第三方组件（Bouncy Castle、Jagged、L2TP 参考实现、mihomo/Leaf 原生库等）沿用各自上游许可；本许可不就第三方代码重新授权。
