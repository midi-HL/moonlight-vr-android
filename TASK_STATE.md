# 当前任务状态

## 2026-12-22 15:29 +08 · 修复码率弹窗遮挡和截图误判

`284b3d77bf64720a8922313e4e7bdac2778bd96f` 的 [Actions 50993803582](https://github.com/midi-HL/moonlight-vr-android/actions/runs/50993803582) 构建、单测、lint 和签名检查通过，隔离 AVD 通过 17/18。六张 GLES 帧验证左右眼在交接时保持原位置。单眼导航在 05-add-choice 误判空白，尚未走到扫码和关于。

两轮截图中，04c 和 04d 均有原生码率弹窗挡住投影。调整 SeekBarPreferenceDialogFragment 的注册顺序，在 Android 显示前隐藏原生窗口。对已添加但尚未附着的窗口也同步透明度和背景变暗参数。离屏姿态测试直接传入本帧设置，避免在 x86 AVD 上改写环境偏好。

单眼导航改验幕布中央的主题面板和文字或强调色，另查码率窗透明度、背景变暗和带小数点的四列数字键盘。相机继续单独检查取景区细节。离线对照两轮共 21 张非相机导航帧，17 张有效图通过，4 张遮挡图拒绝。两张模拟空背景和八张纯色对照均拒绝。下一步只跟踪新修复提交的自动构建和隔离 AVD，检查 04c、04d、05 和 10-about 实帧。

## 2026-12-22 14:47 +08 · 切页回中与隔离渲染回归

已推送到 `vr-target/vr/reset-20261216`。本次执行结果见 15:29 记录。

[Actions 50987406308](https://github.com/midi-HL/moonlight-vr-android/actions/runs/50987406308) 对应 `9c9e0816c15728d36e76a9878ebc5b3f2b937bcc`。构建、签名检查成功。隔离 Android 11 AVD 的原 17 项通过，新姿态交接用例只记录了启动，150 秒超时。06:25:23 UTC 记录 launch test activity，直到 06:27:52 终止前没有 landscape ready。失败帧显示搜索主机，视图树仍有 HostSearchRadarView，没有 PoseScene。去掉首次启动对话框后仍然卡在测试宿主，尚未进入姿态比较。

更正此前的判断。旧计数器对连续相同的标签计数，包含 -1，等待本身还有 10 秒上限。它不能解释 150 秒超时。前次看到壁纸弹窗也不能单独确定根因。PcView 持续搜索可能影响 ActivityScenario 的空闲等待，具体阻塞调用缺少线程栈。

本轮修复在主机和设置页间继续沿用上次的稳定头姿和中心。新增区分当前页面采样的逻辑，切页后立即按回中会等到新页面的首个稳定姿态，旧页面的延迟帧不能抢先处理。隔离 AVD 在 EGL 离屏缓冲区使用生产捕获和渲染代码，逐帧读取左右眼的四色标记。支持原生 Cardboard 的 ARM64 设备保留额外的实窗测试。单眼导航沿用真实 PcView，新增关于弹窗首次绘制前的原生窗口透明度、投影内容与关闭后宿主复用检查。

只跟踪包含此修改的新提交自动触发的 vr-build，核对 9 组 18 项仪器测试、六张姿态帧和 10-about.png。历史运行均不重跑。真实网络串流、头显与传感器、实体手柄、实物扫码仍待设备验收。

## 2026-12-22 02:36 +08 · 软件验证完成，等待真实设备验收

只读核对确认 HEAD 为 `b572cb67400e60a2b7fc68197aa4edb5049bb160`，Actions `50559059795` 成功，隔离 Android 11 AVD 8 组 17 项通过。详细运行、附件、签名、APK SHA-256 和双画幅像素结果记录在工作区 `../RESULT.md`。无需重推、重跑或重新下载。

剩余项目为真实网络串流、双眼头显和实体手柄验收。尚无可用的获准设备测试条件。没有连接辰星电脑或共享模拟器，没有启动模拟器。具备真实设备验收条件后再继续。

## 2026-12-20 08:49 +08 · 构建与隔离 AVD 验证通过

`b572cb67400e60a2b7fc68197aa4edb5049bb160` 已推送至 `vr-target/vr/reset-20261216`。[Actions 50559059795](https://github.com/midi-HL/moonlight-vr-android/actions/runs/50559059795) 第 1 次运行的两个任务均成功。四份附件已核对，两包签名证书一致，下载 APK 与构建报告、AVD 安装前记录的 SHA-256 相符。主包 `943cd2453e65d451370977d316c28738f79ae4dea46d62456c543f6f3cac0aac`，仪器包 `6d07a43c2917d6b3cb0dce7908d45c634c1e96700e9ed763e8d6bc6b09143cc1`。

Android 11 隔离 AVD 的 8 组 17 项全部通过，含主题缓存重绘、启动手动回中和 `VrMonoStreamTest.fullWidthAtBothSourceRatios`。18 张单眼截图均可解码。四张串流截图像素复核显示，16:9 和 21:9 视频均宽 435 px，菜单帧视频底行均为 295，深玫红焦点框上沿 352–353、下沿 375。上沿首行与视频底行相差 57 px，满足 `focus > bottom + 3`。

本次 CI 核对完成，勿重推或重跑。原始日志、四帧测量和附件索引见工作区 `../RESULT.md` 与 `../audit-reset/verified-50559059795.json`。生成测试图的单眼渲染已验证，网络串流、真机头显和实体手柄仍待实测。保持不接触辰星电脑、不操作共享模拟器、不发 Telegram。

## 2026-12-20 · 修复仪器测试包编译

`60611457` 的 [Actions 50548056672](https://github.com/midi-HL/moonlight-vr-android/actions/runs/50548056672) 在 `compileNonRootDebugAndroidTestKotlin` 失败。静态检查、原生、JVM、lint、主 APK 构建通过，未执行签名核验或 AVD。`VrMonoStreamTest.focusTop` 现显式使用 `buildList<IntRange>`，使首尾行属性可解析。颜色、描边、填充和间距要求不变。VR 预览版单独递增为 `12.15.0-vr.20261220` / `121500008`。

## 2026-12-19 · 12 月 18 日 09:01 反馈 · 串流菜单焦点回归

`b7af246e` 的 [Actions 50420312995](https://github.com/midi-HL/moonlight-vr-android/actions/runs/50420312995) 已结束。构建、签名、lint、JVM、原生回归通过。隔离 AVD 16/17 通过，含主题缓存重绘。唯一失败为 `VrMonoStreamTest.fullWidthAtBothSourceRatios` 的 16:9 固定青色焦点断言。归档帧的实际视频底边为 295，深玫红焦点框上、下沿为 352、375。测试已改为按主题识别连续描边与选中填充，保留最小间距和比例断言。离线像素回放识别到 352。合成边界帧验证 +3 拒绝、+4 通过，缺失描边和错误填充拒绝。该结果不代表 Android 仪器执行。

后续提交 `b572cb67` 已完成两个比例的隔离 AVD 验证，见本页顶部。

## DONE · 2026-12-18 辰星 23:07 真机反馈修复与交付

已完整读取 `../feedback-vr-20261217-2307-verbatim.txt`，并在 Linux 容器完成修复、审查、回归和交付。最终源码提交 `77740e5166136b986cfeeeccc23abfdf7ec2b242` 位于 `vr/reset-20261216`，源码改动在交付时保持干净，`vr-target/vr/reset-20261216` 与源码提交一致。交付后仅更新本状态文档和项目交接文档，没有改动源码。

最终版本为 `12.15.0-vr.20261218`，versionCode `121500007`，包名 `com.limelight.vplus_debug.vrreview`。匹配 GitHub Actions [50179885935](https://github.com/midi-HL/moonlight-vr-android/actions/runs/50179885935) 已完成且两个任务成功。JVM 共 1,763 项，1,762 通过、1 项跳过、0 失败和错误。VR 相关 194 项通过，原生回归 3 项通过，lint 为 0 错误、454 warnings、5 hints。隔离 headless Android 11 AVD 的 7 项仪器测试全部通过，保留 18 张单眼截图。

本轮修复覆盖自动回中 epoch 与跨页面姿态保持、扫码页横屏与彩色帧预览、文本/符号/PC 三层手柄键盘、MENU+Shift 短按和长按快捷设置、X/Y 切换键盘层、US Shift 映射、设置编辑器固定行列与文字预览、彩色 A/X/Y/B 提示、统一圆角安全面板、源比例直角串流画面、画面外信息面板和下方操作栏。

预发布 Release [vr-review-20261218-77740e516613](https://github.com/midi-HL/moonlight-vr-android/releases/tag/vr-review-20261218-77740e516613) 已创建并核验。tag 对象和 `targetCommitish` 均为 `77740e5166136b986cfeeeccc23abfdf7ec2b242`，5 个附件均已从 Release 下载逐文件校验。交付目录为 `../deliveries/Moonlight VR 12.15.0-vr.20261218/`。主 APK 大小 44,805,697 字节，SHA-256 为 `c6eecd960a03bb5e28c29cc0a84bf115f2b6c2955a72cc61866165fe6eac9f40`。androidTest APK SHA-256 为 `e07855cb43c546f82eb26b0a241d64f255204ff15d3e0baf82d13c9410e771eb`。

结果文档、单眼拼图和主 APK 已发送至已核实的辰星 Telegram 私聊。消息回执为结果文档 810、单眼拼图 811、APK 812，记录在 `../audit-reset/telegram-send-50179885935.json`。旧 Actions、旧 Release 附件和旧 APK 均未删除，清理数量为 0。

本轮没有连接辰星笔记本、没有弹窗或抢焦点，也没有操作共享模拟器。真实双眼头显、头追、实体蓝牙手柄、实物二维码、Sunshine 配对、真实网络串流和复杂网页控件仍需设备验收。CI 的虚拟相机、合成串流和模拟输入不替代这些真机范围。

恢复后只读核验确认发布流程已完成，当前没有待执行的构建、Actions、Release 或 Telegram 发件动作。

## 2026-12-17 VR 重制预览版已交付，等待验收

[12.15.0-vr.20261216](https://github.com/midi-HL/moonlight-vr-android/releases/tag/vr-review-20261216-a938c7546fd8) 使用 `a938c7546fd80399a55ceff4c8764b075a10d555`。[Actions 50044783867](https://github.com/midi-HL/moonlight-vr-android/actions/runs/50044783867) 两项任务成功，含 WebView 回归。JVM 1,750 通过、1 跳过，VR 182 全过，原生 3 全过，Android 7 项仪器全过。已检查 16 张单眼图。lint 0 错误，无新增警告。

实际标签和发布目标均匹配，5 个附件已回下载核验。对比文档、拼图和 APK 已取得 Telegram 回执。证据见外层 `deliveries/Moonlight VR 12.15.0-vr.20261216/delivery-state.json` 和 `RESULT.md`。旧 CI 与 APK 均未删除，等待确认。无需重跑、重发或安装。下次按验收反馈检查真实头显、相机、手柄、Sunshine 配对和串流内快捷键。下文为历史状态。

## 2026-12-17 WebView 兼容性回归

374b4308 的 Actions 50038722526 构建成功，Android 7 项中 6 项通过。两种视频比例四角检查、手柄精确码率和扫码检查通过。已取回并按 GitHub 摘要校验 mono-50038722526。WebView 日志明确显示旧 Chromium 拒绝 :not(a[href])，导致提取整页失败。改用简单选择器后单独跳过链接，测试含按钮角色的链接仍须唯一。下一步核对修复提交的自动运行和完整证据，禁止重跑旧 SHA、重发旧版。

## 2026-12-17 单眼截图与分区复审

`8fed9d65` 的 [Actions 50029335993](https://github.com/midi-HL/moonlight-vr-android/actions/runs/50029335993) 已通过。1,745 项 JVM 中 1,744 通过、1 跳过，178 项 VR 单测全通过。7 项 Android 仪器测试已执行。逐张检查 14 张单眼图，灰度后摄能看见房间、电视与扫描框，双比例合成视频可见两边标记及独立信息、菜单。发现无头追时菜单打开会使视频倾斜，添加电脑选择窗露出系统导航，已调整并加四角检查。分区审查确认了触控和皇冠子页入口、精确码率、配对错误反馈、应用历史焦点、菜单透明度和内嵌管理页表单问题，已补改动与测试。详细记录在工作区 audit-reset/review-*-8fed9d65.md。

下一步核对本次提交自动触发的 vr-build、实际单眼截图及两包原始报告。合成画面、模拟相机和按键不代表真实设备。版本仍为 12.15.0-vr.20261216，交付状态以工作区 deliveries 下该版 delivery-state.json 为准，禁止重复发布或发件。笔记本仅限 SSH 后台测试，未使用共用模拟器。

## 2026-12-17 扫码、菜单和页面回归

已核实 b66d2ba7240ab2a0da60caf21af84f940ed023f1 的 Actions 49995320559 成功，5 项仪器测试通过，截图在外层 audit-reset/mono-49995320559。旧扫码断言只查到纹理，截图显示预览区为黑色。五张参考图对照记录已在外层 RESULT.md，上一版交付 SHA 为 e2c74ea7，本轮尚未发布或发送。

本次改用 ZXing 解码亮度帧绘制预览，分别检查采样和最终 GL 图。补齐连接中状态、串流下方弹窗及手柄路由、手柄操作卡片、原生列表、帮助与手册正文和网页链接。扩大无窗口仪器测试至 7 项，含模拟后摄与两种合成视频比例的下方菜单。下一步按本提交 SHA 查看 vr/reset-20261216 的 push 运行及截图，不另行触发工作流。通过后分区审查、修复复审、核对最终报告和两包，再预发布、下载回核、Telegram 交付。合成帧不代表真实串流，物理相机、手柄、头显及配对仍待设备验收。笔记本仅限无窗口 SSH 后台测试，共用设备须先排队加锁。

## 2026-12-17 取回设备证据

已核对外层 audit-reset/mono-49983938429，3 项页面测试成功，手柄旅程在进入单眼前卡住，末帧仍是 2D 首页。3f817a95 对应 49991089108 因测试清单与 Compose 的 ComponentActivity 重复声明冲突，未执行 JVM。移除重复声明，单眼先启用再异步启动主页，按实际焦点和 GL 附着判断就绪。下一步核对该修正提交的全套 CI。

## 2026-12-17 单眼与输入接续

5e10e9a1 对应 Actions 49983938429，构建任务成功，单眼任务 154079233802 于 06:08 UTC 超时取消，留存证据 17086865394。后续将设备任务分组限时，逐组保存仪器输出和画面，补 16:9 和 21:9 合成帧、模拟摇杆、开关重开和长按断连用例。应用选择、主机显示选项、设置搜索和数值调整、校准及诊断输入已接入 VR 场景。下一步先查新 SHA 的日志与图片。合成帧不代表真实串流，重制版尚未发布。

## 2026-12-17 Linux 容器接续

在 vr/reset-20261216 上继续。5e4e09b1 对应 Actions 49833941828，构建及 JVM、lint、Native 和两包校验通过，单眼任务因 SDK 默认安装已移除的 tools 包失败，设备未启动。现改为显式 platform-tools，隔离首次启动背景弹窗的测试状态，接下来检查设备日志和真实单眼截图。五图记录见外层 RESULT.md，Windows 仅作测试，使用共享设备前须排队，禁止弹窗。

## 2026-12-16 VR 重制开发中

分支 vr/reset-20261216，基线 5708d352，上次发布 e2c74ea7。已逐张重看五图并记录到外层 RESULT.md。按最新指示只参考 OpenNOW 输入和几何逻辑。重做应用内场景、手柄设置导航、扫码预览和单眼测试。已接入共享 GL 单眼视图、单独 Dock、完整宽度视频与右侧信息平面、页面动作和设置。首轮 b2754e62 对应 Actions 49831608145，1742 项 JVM 中 2 项设置文案失败、1 跳过。已补齐俄文资源，新增串流菜单、次级页面动作和带锁的无窗口单眼手柄旅程。下一步核对新提交的 CI、实看截图、分区复审、修复与交付。旧 CI 与发布回执仅属上版，不重复发送。

## 2026-12-16 07:20 +08 VR 键盘与空间工具已交付

发布与主包绑定提交 `e2c74ea741ce60064061a923de5a4c3c8b46809c`，匹配 Actions `49667256694` 首次通过，预发布附件和 Telegram 文件已下载/发送回核。完整状态、哈希和设备限制见 [vr-result.md](vr-result.md)。当前工作区仅有这一状态文件与结果记录更新；等待辰星对旧 Actions/过期 APK 删除清理作明确确认。未获确认前不删除。

## 2026-12-01 Moonlight VR 交付恢复（历史）

用户已恢复执行，当前只交付 Moonlight VR Android。独立同步器及六个穿戴工程已排除，不再访问或处理。历史跨项目记录不构成当前待办。所有 Gradle/JVM/lint/构建只走 GitHub Actions，共享 MuMu 与实体设备保持不操作。

恢复时实际源码 HEAD=264c0448693c3ce8046696fdffcef7179bf5b74b，仅未知 .reviewnames.txt 未跟踪。匹配 Actions 46521634608 success，严格核验已在 ../audit_reports/delivery-receipt-46521634608-final/receipt.json 通过：1668 JVM（1667通过、1跳过、0失败/错误），lint452 Warning/5 Hint/0 Error、相比匹配基线无新增问题，APK包名/签名/DEX/JNI及远端artifact逐文件一致。此结果不覆盖后续候选。

本轮审查继续补齐输入、core/UI、音视频/native与完整改动diff，报告在 ../audit_reports/final-delivery-20261201/。新确认输入缺陷：数字小键盘Enter漏映射；连续触摸手势被上一次点击的延迟鼠标UP打断。候选源码及JVM回归正在统一复审；最终以交付收据绑定的源码SHA为准。VR review独立版本12.15.0-vr.20261201/code121500002，普通上游版本保持12.15.0/code121500001。

下一步连续执行：补丁/测试独立复审→精确提交推送vr-target→最终SHA完整Actions→严格核验→唯一正确tag预发布及下载回核→限定旧产物清理→交付。最终交付目录为 ../deliveries/Moonlight VR 12.15.0-vr.20261201/，目录下 delivery-state.json 与交付说明记录最终提交、run、Release、包哈希及清理数量；未生成时不声称已交付。仪器测试只编译，真实串流、物理输入与视觉验收未执行。

## 以下均为历史快照（不覆盖当前状态）

### 2026-12-01 早期接续

ACTIVE。当前已验证基线 HEAD 为 33d5da98835f66f95f1062c62678ff41abc514d1，匹配 Actions 46457200512 success；严格收据在 ../audit_reports/delivery-receipt-46457200512-final/receipt.json，1601 JVM/0 failures/0 errors/1 skipped。此后的 dirty 候选尚待新提交 Actions，旧绿灯不覆盖。未知 .reviewnames.txt 保留。

本批候选：DV84/Vivid-HLG 的 decoder transfer/dataspace 统一到协议 HLG base；配置同步 SAF 读取失败中止写回、公开手动恢复加入同一文件锁、快照/身份文件使用唯一 staging+保留旧文件的替换流程、证书预热与恢复/导出共享锁；浮层方向切换刷新位置项顺序修复；暂时缺少外屏时保留用户启用选择。新增 JVM 文件 I/O 故障/并发回归与 Android 偏好/锁行为用例。Android 用例只待 CI 编译，不记为运行通过。

全项目直接语义审查继续，UI/core/input/AV 均有未读或部分读取范围，整体仍 partial。Native/AV 四项 P2（音轨重复恢复、通信麦克风 input key、外屏 holder 销毁归属及捕获目标）交给 review_native_root 按已保存 assignment 实现。共享 MuMu 与实体设备不操作。

用户确认穿戴端为现有六个机型，共 normal/JSC 12 RPK，不新建 Band 6 工程。本轮本机构建 final_20261130r2 的源码绑定复核及包体验证再次通过：12包、1524文件摘要、36项变异检查。同步器当前 868e30c858adaa93ecbc7503800a4e22a0975df2 的重试 Actions 46481544496 仍因账户付款/支出额度在 runner 分配前失败，steps=[]、无新版APK；不得用旧包代替。

Release vr-review-20261201-33d5da98835f 的 targetCommitish 虽写33d5da，但实际 tag ref 是 d64817b4eb99f2b95aa0070e953ebb9b3390f816；不作为最终版本。下一步：自审本批 diff→精确提交/推送 vr-target→匹配SHA Actions→回收独立审查/继续确认修复→最终CI及新的唯一正确tag Release→下载校验→满足门禁后限定清理。当前清理0。

## 最新接续状态（2026-11-30；优先于下列历史快照）

ACTIVE。本轮已完整读取外层《交接文档-Moonlight-VR-2026-11-30.md》、项目约束与工作日志，实时 HEAD 为 717a52a756371c261e8c8cabb76aad032bf50447，分支 codex/vr-audit-modern-controls；vr-target 的最新 vr-build 仍为 46221882485/success。原始 receipt 确认 1516 JVM（0 failures/errors，1 skipped）及 9 条新增 lint warning，严格交付未通过。

已复核接手时 23 个 tracked dirty 路径及未跟踪 helper/tests，保留 .reviewnames.txt。候选修改覆盖确认键归属、反转分辨率、RTL 物理位置、IPv6、图片加载生命周期/缓存、服务绑定及 lint；本轮另修 ABR 菜单改走受 VR 捕获的现有子页栈、Sunshine 被拒认证缓存重新提示、格式化应用 XML 空表访问、剪贴板下载流式限额与失败重试。AppView 的服务就绪等待改为仅后台读取，UI/loader/Binder 状态在可取消返回 Main 后发布，服务断连取消初始化，销毁后不重新创建旧 loader。上述候选均待匹配 SHA 的 Actions。

并行源码复审/修复继续：input 的 HID/Crown/Kishi/USB stop/calibration 历史问题正在按当前源码核实修复；VR/settings、core/network/utils、native/media/build/resources 按分区直接阅读并保存准确覆盖，未读仍记 partial。下一步：精确提交已自审候选并运行完整 Actions → 回收确认修复与全项目覆盖 → 受影响独立复审 → 最终 SHA Actions/严格产物核验 → vr-target 预发布及下载校验 → 仅限定旧产物清理 → 更新交付证据。

本轮用户直接约束共用 MuMu 暂不操作，覆盖下文历史模拟器授权；未运行本地 Gradle/构建、设备 instrumentation、串流或实体输入验收。测试 APK 编译与测试执行分别记录。

## 最新接续状态（2026-11-29；优先于后文历史快照）

后续进度：补丁提交 2d462a30 的 Actions 46221195981 执行 1512 项 JVM，1 failed、1 skipped。失败为原 VrBackKeyOwnershipTest 的“未见过的未来按压释放需淘汰旧归属”边界；已将旧释放保留条件限定为 downTime 小于当前按下，保留旧测试预期。原始 failed.log/JUnit 位于外层 audit_reports/ci-46221195981。下一轮同时纳入显示锚点偏移/旧边距修复，以及 AppSelection 提前退出服务解绑/重复待启动请求和外接显示电量覆盖层定时回调清理。这些新修改均待下一轮 CI；最终全项目复审仍须在匹配 SHA 回归通过后开始。

ACTIVE。当前 HEAD 84fb74c045a422f3aa2e6cac8cc6e48a7ea2654e，分支 codex/vr-audit-modern-controls，目标 vr-target/midi-HL/moonlight-vr-android。本轮基线 6bd5c70b。后续补丁仍未提交，旧 CI 不覆盖它们。

Actions 46164075279 已实时核实 success，headSha=84fb74c0；落盘原始报告 audit_reports/ci-46164075279：1486 JVM、0 failures/errors、1 skipped；lint 0 errors、453 warnings、5 hints；主 APK/androidTest 构建及包内核验通过。仪器测试仅编译，真实 DuoiPad 串流/实体输入/头显与传感器仍 OPEN。

当前待新 CI 的补丁：

- 普通键盘按 deviceId/keyCode/downTime 配对和共享主机键释放；VR BACK 迟到释放不清除新按下。
- Toast 主线程串行与每次显示独立 token、隐藏回调/兼容清理；watchdog 覆盖无障碍延时。60 秒封顶的过时测试断言已修正。
- 数据库 V3 Java Pattern 解析、源库在目标提交后删除、失败保留和当前 UUID 优先；V1 原地事务迁移。独立复核发现真实 V1 为 ComputerName 首列，已修正检测与历史 DDL 夹具，覆盖 version0/1/4。
- 简繁中文浮球动作名称删除旧键盘项；新增真实 XML 合同测试（43 个配置、3 组语义映射静态通过；JVM 未执行）。
- Native 相同 ANativeWindow 重复传入时释放本次新增引用。
- 全项目旧报告确认但未收口的周边项正在分文件修复：CrownStore 异步生命周期及并发预览绑定、诊断页跨手柄状态混合、手册跨文档章节锚点丢失。

下一步：回收补丁并自审完整 diff/异常清理 → 精确暂存提交（保留 .reviewnames.txt）→ 推送 vr-target 并 dispatch vr-build.yml，核对 headSha 和原始报告 → 全项目独立复审并修复确认问题 → 最终 SHA Actions → 目标 fork 独立预发布 Release → 下载校验 APK → 限定范围旧 CI/APK 清理 → 更新交付记录。所有 Gradle/JVM/lint/Android 构建只走 Actions，共用 MuMu 不操作。没有用户暂停要求，不在阶段间停下。

## 先前状态快照（仅供历史追溯）

更新时间：2026-11-29，Asia/Kuala_Lumpur。状态：ACTIVE，继续开发，非暂停。

## 当前目标

收口 VR 背景与图标、移除手机/内置键盘入口、VR 全路径本机输入法禁用、Toast 隐藏、非串流设置侧栏焦点修复；完整自审与 CI 通过后，再做全项目子代理独立审查。需求和历史 bug 见 docs/PROJECT_HANDOFF.md。

用户要求的完整交付流程已固定在 AGENTS.md：持续修复/测试闭环 → 主代理审查全部目标改动 → 匹配 SHA 的回归 CI → 子代理全项目审查 → 修复并回归 → 最终 Actions → vr-target Release → 下载校验 → 清理同工作流旧 CI 与旧 VR APK。日常访问源码直接定位嵌套仓库，不要求用户切换底层会话目录。

## 实时核查与证据边界

- 本轮审查基线：6bd5c70badcf8870e8cae0de90b2be35e96f4a0d；当前代码提交 84fb74c045a422f3aa2e6cac8cc6e48a7ea2654e 已推送至 vr-target/codex/vr-audit-modern-controls，已实时核对远端 SHA 一致。
- Actions 46159479532 对应 3e2f55de，全套 JVM 1483 项（0 failures / 0 errors / 1 skipped）、lint、主 APK 和 androidTest APK 构建成功；它不覆盖后续 Toast 生命周期补丁。
- 当前 Actions 46164075279 对应 84fb74c0，已通过 JVM 单测，正在执行 lint；最终测试数与产物必须下载报告后核对。
- 独立局部审查发现 Toast 弱引用可能漏掉进入 VR 前已显示的提示。已改为强引用登记及定时释放，并补充取消、drain、重复显示后旧回调不误删新登记的回归测试；当前 CI 验证中。
- 已有代码/测试候选：VrPanelView.kt、StreamSettings.kt、VrSession.kt、VrImeWindowFlagState.kt、VrToast.kt、相关 JVM/androidTest。必须以当前磁盘为准。
- 已确认 45 个 Kotlin 文件曾有无效的双重 as Toast 导入，已改成单一 VrToast as Toast 并静态重查；Actions 第一轮已证实该导入部分通过编译，后续错误为 facade 参数兼容。
- 已移除串流主菜单本机软键盘项、停止实例化 Game 内置全键盘、移除悬浮球旧键盘动作并加入旧设置迁移；VR 状态下过滤本机 IME 快捷动作并增加自动弹出队列二次检查。仍需自审所有调用者和测试结果。
- 主代理已核对 IME 窗口标志恢复、Toast 入口替换、快捷动作迁移、分类栏焦点双向路径及新增测试。绘图/导航 AndroidTest 尚未执行，完整全项目独立审查待当前 CI 通过后进行。
- 历史 CI 46113439950 通过的是旧提交 6bd5c70，不覆盖当前 dirty diff；109 项 VR JVM、lint 和两份 APK 是历史结果。
- 新仪器测试未执行；DuoiPad 真实串流、物理手柄/传感器验收未完成。共用模拟器不操作。

## 下一步（按固定闭环连续执行）

1. 收取 Actions 46164075279 的最终结果和原始报告，失败则定位、修复并重跑。
2. 当前 CI 全绿后按目录分区启动全项目独立子代理审查；既有 partial/不可读报告不算通过。
3. 主代理核实确认问题并修复，重复相关测试及受影响部分复审，最后将文档和修复提交一起做最终 Actions。
4. 最终全量 Actions 通过后创建目标 fork 预发布 Release，下载并校验 APK。
5. 按 AGENTS.md 范围删除目标分支的旧 vr-build runs 与旧 VR review APK，保留新 run/Release/APK。
6. 更新日志和交付记录。新仪器测试、真实 DuoiPad 串流和物理输入仍需单独标成未执行/待验收，不影响推进代码和 CI 阶段。

## 完成条件

- 最新请求的代码修改完整，未重新引入已解决的方向/返回/姿态/输入/设置问题。
- 自审全部改动；匹配最终 SHA 的完整 CI 门禁通过。
- 按用户指定顺序完成全项目独立审查并处理确定缺陷。
- 仪器测试、真实串流和物理输入的状态各自明确；未执行项保持 OPEN。
- 可读交付记录含提交、CI、产物、测试范围、待验收项与后续操作。阶段汇报不等于任务暂停。

历史失败记录：Actions 46157675927 的 Kotlin 编译兼容问题已修；46158571099 的两个 JVM 用例触发 Android Looper 全局初始化，增加显式 VR 状态纯测试入口后，46159479532 已通过。保留原始失败含义，不将旧失败改写为通过。
