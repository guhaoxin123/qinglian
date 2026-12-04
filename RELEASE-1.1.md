# 轻连 Little 1.1 · 新增标准 VLESS（预发布）

独立精简版，包名 **`io.ql.little`**，versionCode **2**；沿用 Little 1.0 签名，不替换轻连完整版。

## 下载

- **APK：1,987,662 字节，约 1.99 MB / 1.90 MiB**，低于 10 MB 目标。
- **内置核心**，无需首次运行下载；按实际功能裁剪重编，不是把核心转成外部下载。
- 平台：**arm64-v8a、Android 7+、4 KiB 内存页设备**。16 KiB 设备仍未开放。
- 安装包：`qinglian-little_1.1-arm64.apk`
- 配套源码：`qinglian-little_1.1-source.tgz`；源码标签 `little-v1.1`，开发分支 `little`。

## 本次变化

1. **加入普通 VLESS v0**：UUID、无 flow、`encryption=none`；TCP、TLS、WS、TLS+WS，标准 UDP-over-stream。
2. 修订 Leaf 0.14.2 的 VLESS 请求/响应编码，不再强制 Vision 扩展；处理响应附加字段、短读/分片、EOF、非法版本和 UDP 长度边界；不启用 TLS 明文旁路。
3. 支持 `vless://` 与 Clash VLESS 节点导入；拒绝重复 URI 参数、未知/不兼容扩展和跳过证书校验，不静默降级。
4. 原生核心从固定源码按最小功能集重编，由约 19.76 MB 缩至 3.18 MB；保留 SS AEAD、VMess AEAD、VLESS、Trojan、SOCKS5、TLS/WS、TUN。对应源码、依赖锁、构建工作流及证据一并提交。

**不支持 Reality、Vision、XUDP、VLESS 新加密扩展、HY2、TUIC、WireGuard、gRPC/H2/XHTTP、SS 插件/2022 或自定义 TLS 指纹。** VLESS 裸 TCP/WS 本身不加密，需要加密时使用 TLS/WSS。TLS 必须校验证书。SOCKS5 仍不支持额外 TLS/WS，显式 `udp=false` 不支持。

基础功能保持：订阅 URL / 粘贴 / 文件导入、手动刷新、节点搜索与选择、用户手动连接/断开、前台通知、IPv4 DNS、局域网直连。Clash 只导入节点，不执行规则/代理组。网络和隐私边界见 [README](https://github.com/guhaoxin123/qinglian/blob/little-v1.1/README.md)。

## 验证情况

- CI 通过 **13 项 Rust 合成协议测试**：TCP/UDP 请求头、IPv4/IPv6、短读/分片/Pending、addons、错误版本/截断和 UDP 上限。
- OpenJDK 与 Android ART **各通过 73 项离线断言**。
- 两个运行环境各通过原生库/JNA 加载、**9 份配置语法解析**及不存在 runtime 的 ABI 检查。
- APK 包名/版本、arm64 原生库、资源对齐、v2/v3 签名、输入哈希及构建源码一致性核验通过。
- 签名私钥、GitHub token、用户节点/订阅、测试类均不在发布包中。

**没有安装此 APK，没有做界面实测，没有启动 VPN，也没有使用真实节点验证 TCP/UDP/DNS、网络切换或恢复。离线通过不等于端到端连接通过，所以仍为预发布。** “隧道运行中”不证明互联网可用。完整版和用户现有配置未动。

[验证清单](https://github.com/guhaoxin123/qinglian/blob/little-v1.1/VERIFICATION-1.1.json) · [原生构建](https://github.com/guhaoxin123/qinglian/actions/runs/47280888934) · [构建说明与限制](https://github.com/guhaoxin123/qinglian/blob/little-v1.1/BUILD.md)

## SHA-256

APK：

```text
a83f13caefe94d4276695670387b9bb38088f4ef80c89c01e108bea29c9e0ffd
```

签名证书（与 Little 1.0 相同）：

```text
0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951
```

源码归档校验值见本页 `SHA256SUMS.txt`。

## 发行隔离

本次更新 `little` 分支并新增 `little-v1.1` 预发布，`make_latest=false`。不改写 `little-v1.0` 或其资产，不修改完整版 `main`、`v2.5` 和 `/releases/latest`。每次发布同步对应源码和 APK，不原地替换旧版本。
