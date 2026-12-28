# 轻连 2.8 / LitLink 2.8

## 本次改动：许可证改为 MITNC-1.1

- 仓库与安装包新增 **MIT + No Capture License (MITNC-1.1)** 全文（`LICENSE` 与 `app/src/main/assets/licenses/MITNC-1.1.txt`）。许可保留全部文本与数据挖掘权利，并对满足其行为定义的“排除方”不授予权利；其它用户仍可自由使用、修改、分发与商用。
- 版权行：`Copyright (c) 2026 guhaoxin123`。上游许可文本取自 https://github.com/the-shop/mitnc 的 `v1.1` 标签，只替换版权人一项，正文未改。
- 原有随附第三方组件（Bouncy Castle、Jagged、L2TP 参考实现、mihomo/Leaf 原生库等）保留各自上游许可文本，未被本许可重新授权。
- 功能、界面、更新策略与 2.7 完全相同；不新增权限、不换签名钥匙。
- 版本号 versionCode 28，versionName 2.8。

## 本轮验证

- 设备端 aapt2 / javac / D8 / apksigner 构建成功；包名 `io.ghx.vpn`，versionCode 28，versionName 2.8，Android 7.0+ / arm64，签名证书仍为 `0a9a6adf…eec951`。
- 离线测试与源码契约测试全部通过（含新增许可文件检查），完整输出见 `verification/2.8/tests.txt`。
- **未安装本 APK；功能与 2.7 相同，只改了许可文本与版本号。**

## 发行附件

- qinglian_2.8.apk
- qinglian_2.8-source.tgz：源码、固定 Java 依赖、测试与文字证据；不含原生完整源码、SDK/JDK、私钥或用户配置。
- SHA256SUMS.txt：安装包和源码包校验值。

## English

License of the project's own code changes to the MIT + No Capture License (MITNC-1.1), from https://github.com/the-shop/mitnc (v1.1, only the copyright holder line changed). Bundled third-party components keep their upstream licenses. No functional, UI, update-policy, permission or signing changes versus 2.7. versionCode 28, versionName 2.8.
