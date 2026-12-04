# 固定依赖与来源

| 组件 | 来源/许可 |
|---|---|
| Leaf 0.14.2 | https://github.com/eycorsican/leaf/releases/tag/v0.14.2 ；Apache-2.0 |
| JNA 5.18.1 | https://repo.maven.apache.org/maven2/net/java/dev/jna/jna/5.18.1/jna-5.18.1.aar ；选择 Apache-2.0 授权，含 libffi MIT-style |
| SnakeYAML 2.5 | https://repo.maven.apache.org/maven2/org/yaml/snakeyaml/2.5/snakeyaml-2.5.jar ；Apache-2.0 |

Leaf 固定提交 4cb248086c8a2b746ce11e977244a62f70b728cf；1.1 使用本项目从该源码重编的 arm64 cdylib，不是上游未修改的预编译二进制。native/apply-core.py 与 native/overrides/ 修正标准 VLESS TCP/UDP 帧（无 flow、正确处理响应附加字段/分片/长度/错误），裁剪未使用的 endpoint，未提供 Reality/Vision。配套 leaf.h 与原始源码归档 leaf-0.14.2-source.tar.gz 均保留。

源码归档 SHA-256：f59a9997bca4c600e88733f5f7beb70ab286efecc094dfe14bf793854fcb6a12。

JNA 从 Android AAR 提取 classes.jar 与 arm64-v8a/libjnidispatch.so；不是桌面 JAR 内置的 Linux 库。SnakeYAML 使用原版 2.5 JAR，仅调用 SafeConstructor。构建脚本强制核对四项二进制哈希，详见 checksums.json / tools/VerifyInputs.java。

许可文本、版权说明随 APK 放在 app/src/main/assets/licenses，应用设置页可阅读。Leaf 源码归档包含其构建定义；JNA 源码：https://github.com/java-native-access/jna/tree/5.18.1 ；SnakeYAML 源码：https://bitbucket.org/snakeyaml/snakeyaml/src/snakeyaml-2.5/ 。

**构建记录与限制：**native/Cargo.lock 固定本次解析的依赖；native/tests/Cargo.lock 固定合成测试依赖。native/provenance.json 记录 CI 提交、run、artifact、核心 SHA-256、Rust/NDK 版本；native/evidence 包含编译/测试输出、依赖树、ELF 和导出符号。不包含签名私钥、token 或用户节点。主要输入已锁定，但 CI 系统镜像/apt 未封存，未验证独立构建逐字节一致，不宣称完整可复现 SBOM。Leaf LOAD 已改为 16384 对齐，应用仍保留只开放已验证 4 KiB 页设备的限制。
