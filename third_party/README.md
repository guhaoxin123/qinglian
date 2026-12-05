# 固定依赖与来源

Little 1.4 组合发行版遵守 GPL v3 or later（根目录 COPYING），保留各组件原有许可和版权。无担保。自建时可修改 LittleApp.CERT 并使用自己的签名，无需原作者授权；原签名私钥不包含在源码中。

新增 `libprotocol.so` 通过受限适配器实现 VLESS 扩展、TUIC、HY2；其上游完整源码归档 `mihomo-0455d0d-source.tar.gz`、集成改动 `native/protocol/src/`、构建脚本、Go 锁及证据均在此源码中。

`protocol-module-sources.tar.gz` 包含构建实际使用的 55 个 Go 模块的完整源码（66,343,354 字节；SHA256 `e5608be110e6de6cafa6ef850c0d62b7d8176fa5d13549a38672bbd4ddc4ca44`），清单与每模块许可位置见 `native/protocol/evidence/protocol-module-sources.json`。包括 Go 标准库外的证书根、QUIC/TUIC/HY2、uTLS/加密和 Shadowsocks 桥接依赖；Go 标准库属于 Go 1.26.0 工具链。APK 内同时附全部模块许可证，不携带用户节点。源码归档体积不受 15 MB APK 限制。

| 组件 | 来源/许可 |
|---|---|
| Restricted Mihomo | https://github.com/MetaCubeX/mihomo/tree/0455d0d28c4526937380505153e65a843d8612e8 ；GPL-3.0，集成代码 GPL-3.0-or-later |
| Leaf 0.14.2 | https://github.com/eycorsican/leaf/releases/tag/v0.14.2 ；Apache-2.0 |
| JNA 5.18.1 | https://repo.maven.apache.org/maven2/net/java/dev/jna/jna/5.18.1/jna-5.18.1.aar ；选择 Apache-2.0 授权，含 libffi MIT-style |
| SnakeYAML 2.5 | https://repo.maven.apache.org/maven2/org/yaml/snakeyaml/2.5/snakeyaml-2.5.jar ；Apache-2.0 |

Leaf 固定提交 4cb248086c8a2b746ce11e977244a62f70b728cf；1.1 使用本项目从该源码重编的 arm64 cdylib，不是上游未修改的预编译二进制。native/apply-core.py 与 native/overrides/ 修正标准 VLESS TCP/UDP 帧（无 flow、正确处理响应附加字段/分片/长度/错误），裁剪未使用的 endpoint，未提供 Reality/Vision。配套 leaf.h 与原始源码归档 leaf-0.14.2-source.tar.gz 均保留。1.4 在相同锁定源码/依赖上增加最小 inbound-socks feature，替换为 `native/overrides/diagnostic-socks.rs` 的私有检测通道：loopback、双向鉴权、固定 HTTPS 目标；不开放通用代理监听。新证据在 `native/evidence/1.4/`，旧证据保留。

源码归档 SHA-256：f59a9997bca4c600e88733f5f7beb70ab286efecc094dfe14bf793854fcb6a12。

JNA 从 Android AAR 提取 classes.jar 与 arm64-v8a/libjnidispatch.so；不是桌面 JAR 内置的 Linux 库。SnakeYAML 使用原版 2.5 JAR，仅调用 SafeConstructor。构建脚本强制核对五项二进制哈希，详见 checksums.json / tools/VerifyInputs.java。

许可文本、版权说明随 APK 放在 app/src/main/assets/licenses，应用设置页可阅读。Leaf 源码归档包含其构建定义；JNA 源码：https://github.com/java-native-access/jna/tree/5.18.1 ；SnakeYAML 源码：https://bitbucket.org/snakeyaml/snakeyaml/src/snakeyaml-2.5/ 。

本次还随发行源码提供：
- `leaf-locked-dependency-sources.tar.gz.part01` / `part02`：两份 Cargo.lock 中的 385 个固定版本依赖包（含未选用平台/功能的锁定包），registry 包已逐项核对 Cargo SHA-256，Git 包固定完整提交；按顺序拼接后为 121,399,818 字节 gzip tar，内含 manifest.json。分卷校验见 `leaf-source-parts.json`，不是 Git LFS 占位文件。
- `jna-5.18.1-source.tar.gz`：保留 Java、native、libffi、构建脚本、测试、许可证和文档；仅排除上游 dist、预编译 native JAR 及上游示例 keystore。原始归档哈希及排除清单见 `additional-source-origins.json`。
- `snakeyaml-2.5-sources.jar` / `.pom`：对应 Maven 源码与构建定义，来源和哈希见同一清单。

这些是源码配套材料，不装入 APK；不含本项目发布签名私钥。Cargo 源码分卷可在独立目录按下面命令恢复（要求目标不存在）：

```sh
cat third_party/leaf-locked-dependency-sources.tar.gz.part01 third_party/leaf-locked-dependency-sources.tar.gz.part02 > leaf-locked-dependency-sources.tar.gz
sha256sum leaf-locked-dependency-sources.tar.gz
# 预期 ce13de631c68bb1644d558a1bddef7856031b244a3057921d038234f9cd32db5
```

工具链及常用通用构建工具仍由使用者准备；不宣称此归档可完全离线重建所有上游项目。

**构建记录与限制：**native/Cargo.lock 固定本次解析的依赖；native/tests/Cargo.lock 固定合成测试依赖。native/provenance.json 记录 CI 提交、run、artifact、核心 SHA-256、Rust/NDK 版本；native/evidence 包含编译/测试输出、依赖树、ELF 和导出符号。不包含签名私钥、token 或用户节点。主要输入已锁定，但 CI 系统镜像/apt 未封存，未验证独立构建逐字节一致，不宣称完整可复现 SBOM。Leaf LOAD 已改为 16384 对齐，应用仍保留只开放已验证 4 KiB 页设备的限制。
