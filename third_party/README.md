# 固定依赖与来源

| 组件 | 来源/许可 |
|---|---|
| Leaf 0.14.2 | https://github.com/eycorsican/leaf/releases/tag/v0.14.2 ；Apache-2.0 |
| JNA 5.18.1 | https://repo.maven.apache.org/maven2/net/java/dev/jna/jna/5.18.1/jna-5.18.1.aar ；选择 Apache-2.0 授权，含 libffi MIT-style |
| SnakeYAML 2.5 | https://repo.maven.apache.org/maven2/org/yaml/snakeyaml/2.5/snakeyaml-2.5.jar ；Apache-2.0 |

Leaf 固定提交 4cb248086c8a2b746ce11e977244a62f70b728cf；官方 leaf-android-libs.zip 资产 id 362046532，压缩包 SHA-256 75a41445a85e1bb7b7215c80e98e564b8e5bbf241781e0df0be1a729a1d4efbc。只取 arm64 原生库，未修改二进制。配套 leaf.h 与该提交源码归档 leaf-0.14.2-source.tar.gz 均保留。

源码归档 SHA-256：f59a9997bca4c600e88733f5f7beb70ab286efecc094dfe14bf793854fcb6a12。

JNA 从 Android AAR 提取 classes.jar 与 arm64-v8a/libjnidispatch.so；不是桌面 JAR 内置的 Linux 库。SnakeYAML 使用原版 2.5 JAR，仅调用 SafeConstructor。构建脚本强制核对四项二进制哈希，详见 checksums.json / tools/VerifyInputs.java。

许可文本、版权说明随 APK 放在 app/src/main/assets/licenses，应用设置页可阅读。Leaf 源码归档包含其构建定义；JNA 源码：https://github.com/java-native-access/jna/tree/5.18.1 ；SnakeYAML 源码：https://bitbucket.org/snakeyaml/snakeyaml/src/snakeyaml-2.5/ 。

**可复现性限制：**当前使用上游预编译 Leaf，未从源码重编 Rust 核心；上游该提交没有 Cargo.lock，且存在浮动传递依赖，不能声称提供了该 .so 的逐字节可复现构建或完整锁定 SBOM。Leaf ELF LOAD 为 4096 对齐，当前仅支持 4 KiB 内存页设备；16 KiB 页大小设备连接前会拒绝。
