# 轻连 Little 1.0 · 首个预发布

独立小体积版本，包名 **`io.ql.little`**，不替换轻连完整版。

## 下载

- **APK：7,812,174 字节，约 7.81 MB / 7.45 MiB**，内置核心，无首次运行核心下载。
- 平台：**arm64-v8a、Android 7+、4 KiB 内存页设备**；当前不支持 32 位、x86 或 16 KiB 页大小设备。
- 安装包：`qinglian-little_1.0-arm64.apk`
- 对应源码：`qinglian-little_1.0-source.tgz`，以及本仓库 `little` 分支 / `little-v1.0` 标签。

## 保留的基础功能

订阅 URL / 粘贴 / 文件导入、手动刷新、节点搜索与选择、用户手动连接/断开、前台通知、IPv4 DNS 与局域网直连设置。

协议范围：SS AEAD、VMess AEAD（alterId=0）、Trojan、原生 SOCKS5；VMess/Trojan 按配置支持 TLS/WS，TLS 必须验证证书。Clash 只导入节点，不执行规则或代理组。

为控制体积，移除完整规则库、测速、广告/壁纸、分应用设置、自动更新、Age 加密订阅、IPSec/IKEv2/L2TP 等。**不支持 VLESS、HY2、TUIC、WireGuard、SSR、Reality/Vision、gRPC/H2/XHTTP、SS 插件/2022、自定义 TLS 指纹或跳过证书校验。** 不兼容节点保留并说明原因，不会静默更换协议。SOCKS5 不支持额外 TLS/WS；显式 `udp=false` 不支持。

Little 自身 UID 不进入隧道；订阅下载、核心引导 DNS 走系统网络。DNS 为普通 UDP，不承诺 DNS 全程加密。只提供 IPv4 隧道，IPv6 由 Android 阻断。使用前请阅读 [README](https://github.com/guhaoxin123/qinglian/blob/little-v1.0/README.md) 的完整范围与限制。

## 已完成的验证

- OpenJDK 和 Android ART 各通过 **45 项离线断言**。
- 两个运行环境均通过 JNA/Leaf 加载、**5 份配置语法解析**（含假 TUN fd）、不存在 runtime 的 ABI 检查。
- APK 包名/版本、arm64 原生库、资源对齐、v2/v3 签名、依赖哈希及源码与构建输入一致性核验通过。
- 未包含签名私钥、GitHub 凭据、用户订阅、节点数据或测试类。

**未安装此 APK、未做界面实测、未启动 VPN、未用真实节点验证 TCP/UDP/DNS、网络切换或断线恢复。离线解析通过不等于真实连接通过，所以本版本保持预发布。** “隧道运行中”只表示核心状态，并不证明互联网可用。

## 校验值

APK SHA-256：

```text
1739919adace80068ef801996c82fd7d83b43e6eb44e1892b408278f92459ce8
```

签名证书 SHA-256：

```text
0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951
```

源码包 SHA-256 见同页 `SHA256SUMS.txt`。构建方法及可复现性限制见 [BUILD.md](https://github.com/guhaoxin123/qinglian/blob/little-v1.0/BUILD.md)、[第三方来源](https://github.com/guhaoxin123/qinglian/blob/little-v1.0/third_party/README.md)。

## 发行隔离

本次只创建 `little` 分支与 `little-v1.0` 预发布，`make_latest=false`；完整版 `main`、`v2.5` 和 `/releases/latest` 保持不变。后续 Little 发布同步提供对应源码与安装包，不原地替换已发布版本。
