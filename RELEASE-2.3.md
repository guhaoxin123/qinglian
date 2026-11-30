# 轻连 2.3

## 界面与壁纸
- 简洁的 Aero 半透明卡片与渐变背景，文字、图标和控件不随背景模糊。
- 左侧统一提供 **仪表盘 / 代理 / 配置 / 设置** 四个紧凑入口。手机导航约 64dp，平板约 76dp。
- 按实际可用宽度和系统字体比例适配单栏/双栏；平板限制内容宽度，窄屏、大字体设置行上下排列，保留无障碍字体缩放。
- **左侧设置 → Aero 与自定义壁纸**：Aero 开关、背景模糊强度、系统文件选择器选图、恢复默认。
- 仅保存应用私有副本，不修改系统壁纸和用户原图。限制输入 24 MiB、解码最长边 1600；处理 EXIF 方向并转为 PNG，不复制原图 EXIF 元数据。
- 原子保存，损坏图片或提交前取消保留旧壁纸；导入期间禁用相关控件，页面销毁发出取消。下次导入清理自有缓存中 wallpaper-import-*.image 遗留临时副本。
- 读取图片与生成现有背景使用独立执行器，关闭提供器不在主线程执行。设置 45 秒取消计时，但实际终止仍依赖图片提供器响应取消/关闭。
- 保留管理订阅、＋ 添加订阅、文件/链接/文本导入、统计面板、全局默认模式、ql 转换、应用更新、作者主页、反馈邮箱和本进程 logcat。

## 追加问题修复
- 包含 2.2 的 **TUIC UUID 首字符丢失、斜线导致显式端口回退 443、明显损坏的 Clash 响应覆盖旧缓存** 等修复。
- 查询参数和路径里的 @ 不再抢占服务器分隔位置；SS 保留 Base64 凭据斜线，同时防止路径 @ 改写端点。
- VMess 先分离名称片段再解码，保留明文 authority 形式；JSON 严格有界解析，拒绝重复键、尾随垃圾、非法字符串/数字和过深嵌套。数值端口须为 1–65535 的精确整数，无效显式端口不再默认为 443。
- TUIC / SOCKS 先分割原始凭据再百分号解码，保留编码冒号和字面 +；支持无认证 SOCKS，保留相应协议默认端口。
- Clash 预检补查重复 proxy-providers / proxy-groups、明显错误集合类型、未闭合流式括号；**仍是保守预检，不是完整 YAML/内核语义验证**，不能保证拦截所有损坏高级配置。
- 新增损坏 VMess / Clash 响应不覆盖旧正文与更新时间的回归。
- 继续包含 [2.2 的并发刷新、更新缓存、日志脱敏等修复](RELEASE-2.2.md)，不增加自动连接或重连 VPN。

## 验证结果与限制
最终离线 JVM 回归全部通过：

| 套件 | 检查数 |
| --- | ---: |
| ParserMore / AeroLayout | 59 / 13851 |
| Config / Sub / DocumentImport | 107 / 53 / 149 |
| Appearance / Speed / Interval | 20516 / 247 / 40 |
| Traffic / Format / Profile | 64 / 602 / 2016 |
| UpdateQl / UpdateEdges / SessionEdges | 594 / 97 / 505 |
| UriEdges / TunStatus / Signature | 3708 / 14 / 44 |
| ManagerEdges | 34 |

- Speed 次数与计时有关，此次最终运行 247 项；源码接线检查另有 118 + 25 项通过。
- 独立测试包 io.ghx.vpn.uitest 无网络权限、无 VPN 服务、无原生库，仅使用合成图片/配置。分批通过 **29 种 Android 合成布局**：手机 10、平板 15、英文 1.5 倍字体 2、自定义壁纸 2；测量并查看代表截图。
- **21 项壁纸基础检查通过**：有效导入、损坏/超限拒绝、失败保留旧图和设置、预先取消、EXIF 旋转、元数据处理、模糊缓存、恢复默认不修改原图、临时副本清理等。
- **慢图片提供器异步取消测试在本机锁屏后台超时，原因尚未确定，不计为通过。** 组合布局测试曾超时，分组后全部布局通过。不能据此宣称任意提供器都可及时终止。
- 布局测试通过反射构建视图，不运行生产应用生命周期；不等同于实际导航、旋转、多窗口、系统文件选择器或后台恢复端到端验证。
- **未开启 VPN，未做真实节点、订阅或连接流量测试。** 不执行 SelfTest；未验证连接态性能及所有高级 YAML。源码接线检查不能替代运行测试。
- 正式 APK 完成 aapt2 / javac / D8 / 打包；v2/v3 签名校验通过，原签名一致。正式 APK 不含离线桩或测试入口。
- 包名 io.ghx.vpn，versionName 2.3、versionCode 23，Android 7.0+、arm64；原签名覆盖升级，无需卸载/清数据，保留已有数据格式，不主动重置订阅、节点选择和设置。
- 公开证书 SHA-256：0a9a6adfe1f9d72ea7acb819dbfb84723c427b10ab3128f7fff8517388eec951。启动签名检查不是不可绕过的防篡改；日志脱敏非绝对保证。
- 源码归档仅含 app、tools 和版本文档，不含工具链、原生二进制、私钥、令牌、用户配置或构建产物；签名测试夹具仅为公开证书。

## 文件
- qinglian_2.3.apk，26,801,222 字节
- APK SHA-256：c680d61db71eb6903eb9e40bbc6d1123e3875bdc96e8ba9037fe6e5d511bf1c2
- qinglian_2.3-source.tgz

## 复现测试
在构建工具链环境执行 sh tools/test-offline.sh；Node 环境执行 node tools/testsrc/AuditTunContract.js 和 node tools/testsrc/AuditAeroContract.js。

Android 隔离测试须在全新输出目录运行 sh tools/uitest/build.sh，安装测试 APK 后分组运行：

    am instrument -w -e suite phone io.ghx.vpn.uitest/io.ghx.vpn.uitest.RenderAudit
    am instrument -w -e suite tablet io.ghx.vpn.uitest/io.ghx.vpn.uitest.RenderAudit
    am instrument -w -e suite scaled io.ghx.vpn.uitest/io.ghx.vpn.uitest.RenderAudit
    am instrument -w -e suite wallpaper-basic io.ghx.vpn.uitest/io.ghx.vpn.uitest.RenderAudit

wallpaper 组另含尚未完成验证的慢提供器异步取消检查；不要将命令超时视为通过。
