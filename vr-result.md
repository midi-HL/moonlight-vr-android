# Moonlight VR 键盘与空间适配交付记录

## 2026-12-16 06:50 +08 构建检查点

五个新提交已写入 Git 并推送。分支 `vr/background-and-menu-fix` 当前交付候选为 `e2c74ea741ce60064061a923de5a4c3c8b46809c`。[Actions 49667256694](https://github.com/midi-HL/moonlight-vr-android/actions/runs/49667256694) 已核对 headSha，第一次运行中。后续先查询同一运行进度，无需手工触发或再次推送。

- `d3dcdb6a` 改正黄昏背景渐变，缺少纹理时重新分配，避免用 0 注册视频输出。增加 shader 与离屏 GLES 回归。
- `82601573` 取消串流协商后阻止继续发起恢复、退出或启动主机应用的请求，加入 5 项假回调回归。已发送的请求无法撤回。
- `29fd8b3e` 在 Actions 增加两个 APK 的包名、签名、文件摘要及对应源码记录。
- `33f6feb1` 依据游戏摇杆校准、径向死区、扳机与 HAT 判定回中。修复缓慢松杆漏入游戏以及断连后长按定时器误开菜单。低于 4% 的小幅漂移可在持续 250 毫秒后恢复操作。
- `e2c74ea7` 补齐五套资源中的控制栏入口和背景设置说明。分区复核及 `git diff --check`、XML、工作流静态检查完成。底层设备和真实串流仍未实测。

本版未发布、未外发、未清理历史产物。待 Actions 结束，取回本次报告，核验签名与历史指纹、包名、版本、哈希及内容，再执行预发布和下载比对。

## 2026-12-16 07:20 +08 最终交付

主分支记录的发布源码/二进制提交为 `e2c74ea741ce60064061a923de5a4c3c8b46809c`。GitHub Actions 49667256694 attempt 1 成功，1,729 JVM 测试中 1,728 通过、1 项非 VR corpus 测试跳过；VR 24 个套件 162 项全通过；Native 3/3；lint 0 错误、453 警告、5 提示，没有相对匹配基线新增警告。主包和 androidTest 包均成功编译，包名、v1/v2 签名及证书与已知审查签名一致。两个 APK 和所有 CI 报告保存在外层 `audit-vr-20261215/artifacts-49667256694/`。

Release `vr-review-20261214-e2c74ea741ce` 已发布到 `midi-HL/moonlight-vr-android`，标签对象 SHA 与 targetCommitish 均核实为上述完整 SHA。6 个附件已重新下载逐一核对哈希。发布 URL 见外层 `vr-result.md`。主 APK SHA-256 为 `e5c28936ade1cbcf3a0b7d792325a6c757186bb61eb55eb43dac7581aa2f20b7`，测试 APK 为 `7e490337503a64fa69b8865527124d189e9051827a5a7dd08a6c484f21c88425`。证书 SHA-256 为 `51ac52712d2eb224f4d6f8a3c71804d41353ab0c05178d0d22d9dd8a2f4b2ffa`。

交付目录 `../deliveries/Moonlight VR 12.15.0-vr.20261214/` 包含主 APK、单独的 androidTest APK、7 页概念 PDF、索引图、结果说明、验证收据和 SHA256SUMS。所有交付附件均低于 1 MB，主 APK 除外。Telegram 已向核实的 `@Edwin_hlcx` 私聊发送 APK、结果文档、PDF 和索引图，发送回执记录于 `../audit-vr-20261215/telegram-send.json`。

尚未连接或操作共享安卓模拟器，未执行安装、仪器测试、真实手柄、头显或主机串流验收。外层 `deliveries` 中此前无过期 APK。旧同分支/同工作流 Actions run 和两份旧 VR review Release 的 APK 附件仍保留，待明确批准后才能做删除类清理。此次离屏安卓测试 APK 只编译，不代表设备执行通过。

## 2026-12-16 06:30 +08 恢复检查点

重置前最后完成的是只读状态核对。`vr/background-and-menu-fix` 本地与 GitHub `midi-HL/moonlight-vr-android` 的分支提交均为 `1a866601d674056854f431bfd6fc5d2e74a53009`。远端只有两份历史预发布。本轮尚无新 Release、安装、设备运行、发件或删除记录。

- `2e412752` 是原修复基线，已有左右眼、Cardboard V2、背景、菜单和返回键改动。`b5f5af62` 加入键盘与工具，`1a866601` 完成输入隔离、渲染资源恢复、离屏测试和概念附件。Review 版仍为 `12.15.0-vr.20261214`，版本码从 `121500004` 升至 `121500005`，普通版不变。
- 已连接串流时，同一手柄长按 START + SELECT 或 MODE 500 ms，按 A 进入默认选中的 VR 键盘。方向键或摇杆移动，A 输入，B 或 × 关闭。Shift 切换美式符号，四种修饰键支持单次与锁定。工具横向角宽固定 52°，随幕布下沿外移，控制栏、键盘、快捷设置互斥。无头追时必要的临时缩幕不会改写设置。
- `docs/vr/stream-tools.md` 区分原功能与新增内容。`docs/vr/concepts/` 已提交七页 PDF 和索引图，均小于 1 MB。图 01–04 是本版形态，图 05–07 是后续提案。
- Actions `49590982316` 第二次尝试通过，绑定 `1a866601`。JVM 1717 项，1716 通过、1 跳过，VR 155 项全部通过。lint 0 错误、453 警告、5 提示，Native 3/3。主 APK SHA-256 为 `7a4c6b535b07964549174380ec82730be75fd29776833431e483e1e527fa106b`。两包和原始报告已保存在外层 `audit-vr-20261215/artifacts-49590982316/`，无需再次下载。
- 接续时黄昏背景反向 smoothstep 修复及 `VrEnvironmentShaderTest` 已落盘，尚无匹配新构建。三个分区继续补齐审查。下一步为收口确认问题、提交、推送和验证匹配 SHA 的 Actions，然后发布、下载回核与交付。
- 仪器测试仅编译。尚待安排安卓模拟器，未连接设备、未占锁。实际头显、蓝牙手柄与主机串流未验收。
