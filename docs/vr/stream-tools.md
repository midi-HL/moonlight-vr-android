# Moonlight VR 空间适配与键盘

七页概念图按使用状态排列。PDF 每页为 1920×1080，文件小于 1 MB；索引图也小于 1 MB。图中主机名、赛车帧及性能数值均为示例。

- [七页概念图 PDF](concepts/Moonlight-VR.pdf)
- [七图索引预览](concepts/Moonlight-VR-index.jpg)
- 图 01–04 展示本版提案，图 05–07 标注后续适配提案，详见下表。

绘图按单眼融合示意，字号和画幅为了讲解做了调整。设计依据为目标分支原修复提交 `2e412752e203496720c31d635e0c80ef0859c803`。下文路径以 `app/src/main/java/com/limelight/` 为起点。

## 本版形态

| 图 | 继承的能力 | 本次新增的摆法与操作 |
|---|---|---|
| 01 入口 | `vr/VrKeys.kt`、`vr/VrGamepadRouter.kt`、`vr/VrSession.kt` 已处理同一设备 START + SELECT 或 MODE 长按 500 ms。 | 已连接串流中唤起四项控制栏，默认选中 VR 键盘，左右移动，A 进入。继续和 B 收起，居中沿用原来的姿态重置。未串流的页面仍可直接进快捷设置。 |
| 02 输入 | `Game.toggleVirtualKeyboard()` 为空。`res/layout/layer_6_keyboard.xml` 引用主键盘、导航、数字和迷你页，`binding/input/advance_setting/KeyboardUIController.kt` 保留单次和锁定逻辑。`gamemenu/GameMenu.kt` 的主机键盘发送 Win + Ctrl + O。 | 重排 PC 主键区和常用功能键，按键不依赖触摸。Shift 切换美式标点。修饰键按一次蓝色，再按橙色锁定，第三次取消。确认时才发完整按下和松开，防止关闭后主机残留按键。保留系统 IME 禁用策略。 |
| 03 空间 | `vr/VrSettings.kt` 和 `vr/VrScreenGeometry.kt` 的默认平面幕布距眼睛 2.2 m，宽 2.8 m，横向约 65°。大小 0.75 至 1.45 倍，距离 1.6 至 3 m，弧度 0 至 1。 | 工具面朝观看者，中心半径 1.55 m，横向 52°，上沿在幕布最下方射线外 3°。幕布变大，工具下移且保持大小。控制栏高宽比 1∶5，键盘和设置为 2∶5。三个状态互斥，不叠画。 |
| 04 设置 | `vr/VrQuickPanel.kt` 的设置项、`vr/VrViewerProfile.kt` 的 V2 校准、`vr/VrPanelView.kt` 的深底青绿强调色。 | 串流中一页四行，左右调节，A 切换编辑，B 先结束编辑再关闭。工具与幕布共用场景朝向，低头可看清。头追关闭或姿态尚未就绪且大幕遮住工具时，临时缩小主幕到工具可留在标称可视角内，不改偏好值，关闭后恢复。 |

参考图只借鉴主面板、焦点提示与悬浮控制栏的层次和直角幕布外的侧窗布局。保留 Moonlight 的主机串流流程。

打开工具时，幕布仍是平面或弧面直角视频。独立工具占据幕布之外的空间。头追正常时保留设定幕布尺寸，大幕布需低头。无头追时为避免主幕遮住工具，会临时缩小主幕。几何按 Cardboard V2 标称视场拟合，实物可视范围还会受镜片和佩戴位置影响。若主机不是美式键位，显示的符号和实际输出可能不同。本次未把触摸拖动、迷你模式、凝视选字或实体手柄射线作为输入方式。

## 新增提案与所需条件

| 图 | 原项目证据 | 需要新增 |
|---|---|---|
| 05 连接 | `PcView.kt` 有手动添加、扫码、配对、唤醒。`discovery/DiscoveryService.kt` 负责发现，`nvstream/http/ComputerDetails.kt` 存在线与配对状态，`AppView.kt` 启动串流。 | 添加卡片独立置于下方，焦点限在卡内，关闭返回原位。现有弹窗仍可能压暗背景，见 `vr/VrWindowCapture.kt` 对 dimAmount 的处理。 |
| 06 侧窗 | `perfhud/PerfHudModel.kt` 的 PerfHudSnapshot 和 `PerformanceOverlayManager.kt` 有帧率、网络往返和解码延迟。原性能浮层仍在普通界面里。 | 右侧独立双眼只读窗与固定开关，另需传递实时快照、计算右边界、安排刷新和回收。无主机 GPU 温度、聊天或下载进度数据。 |
| 07 扫码 | `PcView.startQrScan` 调用 ZXing，`handleQrPairResult` 识别 moonlight://pair，Manifest 已声明 CAMERA。 | 相机预览进入双眼需处理运行时权限、实时纹理、方向校正、视野和生命周期。识别后显示确认卡。Cardboard 镜片二维码另需解码和参数校验。 |

## 其他边界

- `vr/VrTheaterRenderer.kt` 已有黄昏、深空和极简网格背景。原串流采用一帧视频双眼观看，投影贴图保持原比例。图形和文字为手工 SVG，不依赖生图服务。
- `utils/VrToast.kt` 在 VR 隐藏应用 Toast。`NotificationOverlayManager.kt` 管的是网络质量。手机通知镜像属新提案，需 NotificationListenerService、用户手动授予通知使用权、隐私披露、按应用过滤和关闭开关。
- `Game.kt` 将音量键指向手机媒体流，Manifest 已声明 MODIFY_AUDIO_SETTINGS。空间音量控件仍需开发。主机音量需要单独适配媒体键或主机端协作。无一键回主页、自动跟随或凝视停留的交付承诺。
