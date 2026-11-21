# Composer 验收记录与后续清单

更新日期：2026-11-22。

## 模型与推理强度菜单：本轮收口

按用户确认，模型菜单和推理强度菜单以当前结果收口，不再为剩余细小差异调整像素、字距或补偿值。入口使用正常 `letterSpacing = 0.sp`。本结论覆盖浅色主题下已实测的默认／悬停和模型选择过渡，不表示所有输入方式、主题、模型能力及请求链路都已验收。

已验证：

- 两个菜单的默认／悬停，模型行高亮及旋钮放大；悬停不改变模型、档位或菜单层级。
- 空等级模型选中后保持模型列表，入口显示「中」，无滑杆；关闭重开直接进入模型列表。
- 空等级切回支持 medium 的模型，选择当下直接恢复推理菜单和中档滑杆；关闭重开保持中档，恢复后的滑杆可操作且悬停正常。
- 显示兜底与请求意图分离：组件导出及回归测试确认空等级请求为 `null`，切回支持模型后为 `medium`。完整应用只验证界面，没有发送推理请求。
- 「默认」槽位保留，选择默认后重选同一模型仍保持默认。
- 临时指针工具的 hover 只发送移动事件。完整应用 24 份状态记录来自同一 JVM／窗口；截图已打开检查，测试窗口正常关闭。

空等级属于 **synthetic 合成场景**，原版查询缓存注入与完整应用临时配置不能证明真实供应商模型能力为空。完整应用使用两个测试模型，原版／组件基准含 16 个模型，不比较二者整窗像素。

### 保留差异

| 项目 | 实测结果 | 收口处理 |
| --- | --- | --- |
| 普通 Sol 单字档位入口宽度 | Compose 148 px，原版 147.140625 px，差约 0.86 px | 在 1 CSS px 容差内，不调整 |
| 空等级入口及切回后尚未关闭的入口宽度 | Compose 161 px，原版 159.953125 px，差约 1.05 px | 比较器仍标 DIFF；本轮接受保留，不加补偿 |
| 入口图片 | 14 个状态的文字一致；像素差异 8.16%～48.38%，超过原 8% 阈值 | 保留报告，不把文字通过写成像素通过；不继续调像素 |
| 默认槽位 | Compose 范围 0..5，原版 0..4 | 按约定保留，属于行为差异，不归为细小像素误差 |

通用菜单报告的尺寸／悬停检查通过，四张菜单图片差异为 1.22%、1.22%、4.38%、4.43%（该次默认模式只报告像素差异）。空等级专用报告仍是 `DIFF (26 checks)`：4 条档位数、8 条入口宽度、14 条入口图片；菜单几何及菜单像素检查均通过。收口没有改写基准、修改检查阈值或把 DIFF 改成 PASS。

### 证据索引

以下为本机产物，`build/` 清理后可能失效；本文件保留结论和范围。

- [完整应用报告、动作及截图](../../build/compose-hot-reload/full-app-entry-wsfnmxv8/accepted-manual/report.md)
- [完整应用离线审计](../../build/compose-hot-reload/full-app-entry-wsfnmxv8/accepted-manual/audit.json)
- [模型／推理菜单离线报告](../../build/replica/composer-entry-menu-accepted/report.md)
- [空等级场景离线报告](../../build/replica/composer-entry-actual-accepted/report.md)
- 原版输入：`build/replica/composer-manual.gVklRR/reference/`、`build/replica/composer-entry-reference/`。

两个导出测试各 1/1 通过，`ComposerEffortIntentInteractionTest` 1/1 通过。完整应用以撤掉补偿后的版本重新构建启动，该轮未触发热更新；MCP 为 `connected=true`、`buildContinuous=false`。源码／构建输入散列核对和 `git diff --check` 通过。

## 首页加号建议面板（HARNESS-78）

原版面板经真实加号按钮打开，范围为首页空白 composer 的 `Popup`；Compose 使用独立弹层与真实行部件，不用截图代替 UI。没有 `role=menu` 根节点，也不执行行项目业务动作。selector 配方在 [composer-add.selectors.json](../../scripts/replica/composer-add.selectors.json)，只含实测 DOM 选择器和交互步骤，不含用户数据；不改旧 `selectors.json`。

原版采集使用完整 736×320 面板，r3 有 8 个完整可见行和 2 个 heading。底部 fade 留在组件截图中，但不纳入行几何项。默认态第一项高亮；指针悬停第二项「附加 Claude」后高亮迁移；外框和按钮无 transition/animation。采集器 blur 观察记录在 [blur-close-observation.txt](../../build/replica/composer-add-h78-rVGQrQ/blur-close-observation.txt)；已修正为仅 blur 组件内部焦点，回归测试 [component-tests-r3.log](../../build/replica/composer-add-h78-rVGQrQ/component-tests-r3.log) 40/40 通过。

复现新一轮原版采集时为输出目录使用新路径：

```sh
node scripts/replica/extract.mjs component \
  scripts/replica/composer-add.selectors.json composer-add-menu \
  build/replica/composer-add-h78-rVGQrQ/reference-menu-new
```

Compose 导出默认和安全第二项 hover 截图及行为证据：

```sh
REPLICA_COMPONENT_BASELINE="$PWD/build/replica/composer-add-h78-rVGQrQ/reference-menu-r3" \
REPLICA_COMPONENT_ACTUAL="$PWD/build/replica/composer-add-h78-rVGQrQ/actual-menu-new" \
  ./kotlin test --build-dir=/tmp/kmp-h78-build -m shared -p jvm \
  --include-classes=im.hikaru.harness.client.app.ComposerComponentDumpTest
```

离线严格比较：

```sh
node scripts/replica/verify-components.mjs \
  build/replica/composer-add-h78-rVGQrQ/reference-menu-r3 \
  build/replica/composer-add-h78-rVGQrQ/actual-menu-new \
  build/replica/composer-add-h78-rVGQrQ/report-menu-new --strict-pixel 0.08
```

本轮最终产物为 [r3 reference](../../build/replica/composer-add-h78-rVGQrQ/reference-menu-r3/)、[r6 actual](../../build/replica/composer-add-h78-rVGQrQ/actual-menu-r6/) 和 [r6 strict report](../../build/replica/composer-add-h78-rVGQrQ/report-menu-r6/report.json)。报告 `PASS`, `pixelMode=strict`，reference SHA-256 `dc947197f4af80405e100074df70d007f41cc8af768b8b5de66ea8bfbbf4eec3`，actual SHA-256 `c52033cdb6d6b743bb4c1b65c17558cc9b0a961c3a2bf40b96df53c6c59f4def`。86 项检查由 84 项几何和 2 项 default/hover 像素检查构成；几何容差 1 CSS px，最大实测误差 0.5625px，像素差异比率分别为 1.623% 和 1.631%。[按钮 r6 strict report](../../build/replica/composer-add-h78-rVGQrQ/report-button-r6/report.json) 也通过，14 项由 12 项几何及 2 项像素检查组成，default/hover 像素差异均为 0%。[验收目录](../../build/replica/composer-add-h78-rVGQrQ/) 的 `menu-export-r6`、`menu-verify-r6`、`button-export-r6`、`button-verify-r6` 各保留 `.log` 和 `.exit`，退出码均为 0。

键盘选择证据已重采：测试在每次键盘打开前将指针移动到弹层外，记录所有被选中及悬停行，并断言 Enter 和 Space 打开时均为 `selected=[AddFiles]`, `hovered=[]`；真实指针悬停第二行时 `selected=[AttachClaude]`。证据位于 [interaction-checks.json](../../build/replica/composer-add-h78-rVGQrQ/actual-menu-r6/interaction-checks.json)，组件默认、hover、滚动和键盘焦点图均在 actual 目录。测试也验证方向键高亮、Escape 关闭并恢复编辑器焦点、Tab 聚焦加号。`HarnessApp` 为 Home 和线程 pane 显式传入 `isHomeComposer`，不依赖 session 是否为空。只有 Home 使用新菜单并拦截无修饰正向 Tab；Shift+Tab 和其他修饰键保留原行为。没有 active session 的 pane 仍打开原有 `HarnessPopover` 菜单，状态按 host/session 重置。线程菜单及 Shift+Tab 尚未在本轮完整桌面窗口复测。

r5 曾使用隔离 `/tmp` home、合成 fixture 和无效本机端点启动完整 `jvm-app`。窗口和屏幕捕获均失败（`screencapture` 返回 `could not create image`）；没有本轮完整窗口截图，旧截图和黑屏 `final-open.png` 均不作为本轮验收证据。采集的行 computed style 为 `transition-property: all`, `transition-duration: 0s`, `transition-timing-function: ease`, `animation-name: none`, `animation-duration: 0s`, `animation-timing-function: ease`；外框和按钮无 transition/animation。底部滚动淡出不是时间动画：原版 `vertical-scroll-fade-mask` 使用 `animation-timeline: scroll(self y)`, `animation-duration: auto` 和 16px 底部渐隐 mask。完整窗口视觉和交互的最终截图仍待可用的屏幕捕获环境；线程菜单及 Shift+Tab 也未在本轮完整窗口手动复验。

## Composer 交互覆盖盘点

这里的“待验收”指：尚未在本轮证据中完成原版采集、对应 Compose 结果及完整窗口手动核对。源码存在或测试存在不等于完整窗口已验收；历史宽泛的功能完成标记也不能替代本轮记录。本轮已重跑加号按钮／菜单的组件测试和 strict 对比，仅取得组件截图；完整窗口捕获失败，下表其余交互未因此视为已验收。

| 优先级 | 交互范围 | 已有覆盖 | 下一步补验重点 |
| --- | --- | --- | --- |
| P0-1 | 输入、换行与发送快捷键 | `LiveConversationInteractionTest` 已有 Enter／Shift+Enter、快捷键设置、忙碌防重复与提示文案用例；编辑器有 IME composition 和 Enter 长按保护 | 完整窗口用真实中文输入法确认候选时不误发；单行／含真实换行／仅自动折行；Enter、Shift+Enter、⌘+Enter 三种设置路径；长按、失焦再返回不重复发送或卡住；核对 tooltip 与实际动作 |
| P0-2 | 发送／忙碌／停止／错误恢复 | 同一交互测试及 `ConversationControllerTest` 有空白、断连、阻塞提示、创建／发送失败、取消与草稿保留用例 | 空白和无模型；有阻塞原因时 tooltip、点击后的「无法发送消息」及关闭；创建中／发送中不重复；运行中点击停止和 Escape、停止失败可重试；失败前后草稿是否正确保留 |
| P1-1 | 权限菜单 | `LiveConversationInteractionTest` 有选择／双主题弹层用例，`LiveHarnessConversationInteractionTest.permissionPreferenceIsIsolatedPerConversation` 检查会话隔离 | 四项默认／悬停／选中，关闭重开、切换会话后的文案和状态；与模型／加号弹层切换；当前权限是 UI 偏好，不以菜单切换证明运行时权限门控生效 |
| P1-2 | 加号菜单与附件 | 已有菜单可用／不可用项测试、`ComposerAttachmentsTest` 和 `ComposerAttachmentDesktopTest`；桌面已有文件选择器与 UTF-8 文件读取 | 原生选择器打开／取消／多选；去重、移除、长文件名、多附件溢出；超限、二进制／不可读文件错误及草稿保留；“文件和文件夹”文案与当前仅普通文件实现的边界；禁用项不可误触 |
| P1-3 | 草稿与会话状态过渡、编辑重发 | controller 有取消编辑恢复草稿、编辑分支、发送中编辑、重连／切主机隔离测试；完整 Harness 的替身连接测试覆盖部分切换 | 欢迎页首发进入线程；切会话／主机、同主机断连重连时草稿和模型偏好；编辑旧消息后取消／发送，避免丢失新草稿或污染其他会话 |
| P1-4 | 键盘焦点、弹层关闭与指针操作边界 | r6 组件测试已验证 Tab 聚焦加号、Enter／Space 打开、方向键迁移高亮、Escape 关闭回焦、第二行悬停，以及无 active session 的 pane 仍打开旧菜单；历史整窗记录不作为本轮验收证据 | Shift+Tab、不同弹层切换；滑杆拖动两端／越界释放、多模型列表滚动到末行。记录可用性，保持已收口菜单外观 |
| P2-1 | 更多能力和不可用状态 | `ComposerPresentationTest` 有失效能力、组合约束、缺失模型、medium 不允许等逻辑用例 | 没有可选模型、当前模型被移除、忙碌时打开入口、空等级切回不支持 medium 的模型、仅一档／未知档位／最高档；完整应用观察结果不由静态 fixture 代替 |
| P2-2 | 布局、主题与 Composer 上方项目条 | 有短窗口、420／600／1440 宽度及双主题布局测试；本轮完整应用仅浅色 1000×680 | 长输入内部滚动、窄／矮窗口、深色、缩放后控件可达与弹层不裁切；欢迎页／线程底部差异；项目／工作位置／环境入口实际导航和取消后的草稿保持。其他页面的项目测试不等于这条入口已验收 |
| 边界记录 | 听写、空输入语音按钮及加号菜单禁用功能 | 工具栏源码明确听写未接线，语音为空输入占位；加号的计划、绘图、插件等多项不可用 | 只核对禁用、焦点与提示是否真实，不把这些列为已完成语音／插件能力，也不借验收扩展实现范围 |

实现和测试入口：

- [编辑器与快捷键](../../apps/shared/src/im/hikaru/harness/client/app/LiveConversationComposer.kt)、[工具栏与弹层](../../apps/shared/src/im/hikaru/harness/client/app/ConversationComposerToolbar.kt)、[显示及能力逻辑](../../apps/shared/src/im/hikaru/harness/client/app/ComposerPresentation.kt)
- [Composer 交互测试](../../apps/jvm-app/test/im/hikaru/harness/desktop/LiveConversationInteractionTest.kt)、[完整 Harness 替身连接交互测试](../../apps/jvm-app/test/im/hikaru/harness/desktop/LiveHarnessConversationInteractionTest.kt)、[菜单栈测试](../../apps/jvm-app/test/im/hikaru/harness/desktop/ModelPickerStackInteractionTest.kt)
- [controller 测试](../../apps/shared/test/im/hikaru/harness/client/conversation/ConversationControllerTest.kt)、[能力与显示测试](../../apps/shared/test/im/hikaru/harness/client/app/ComposerPresentationTest.kt)
- [附件材料化测试](../../apps/shared/test/im/hikaru/harness/client/conversation/ComposerAttachmentsTest.kt)、[桌面文件读取测试](../../apps/jvm-app/test/im/hikaru/harness/desktop/ComposerAttachmentDesktopTest.kt)

2026-11-02 的功能审计曾写“附件显式禁用”；当前桌面已有可用文件选择器，应以当前实现及上述待验项目为准。类似历史记录仅作背景，不直接沿用为当前结论。

### 探索清单

按上表的优先级，在当前任务范围内逐项核对。先用 CDP 实测原版；原生文件选择器、真实 IME 等 CDP 无法覆盖的部分，再用系统级交互验证。以下是探索项，不代表原版一定支持，也不自动扩大实现范围。

- **数据与布局**：输入为空、单行、多行粘贴、自动折行、超长无空格文本，直到编辑器达到最大高度并滚动。附件用无用户数据的测试文件，覆盖单项、多项、容器溢出和数量上限，以及文本、图片、其他类型、长文件名、同名文件和含特殊字符或 emoji 的文件名。记录图标、截断、换行、滚动或折叠方式。**添加或移除附件等操作改变布局时，验收整个 Composer**：核对容器高度、输入框与占位提示、附件区、加号及发送按钮的位置，不只比较新增的附件条。
- **控件与交互**：核对默认、悬停、键盘焦点可见、按下、禁用、选中和加载态。按场景实测 Tab／Shift+Tab、Enter／Space、Escape、方向键、Home／End、修饰键快捷键、粘贴和真实 IME 候选确认；核对单击、双击、右键、长按、拖入文件、拖拽排序、外部点击和滚轮。记录弹层打开、关闭以及移除附件后的焦点去向。
- **流程与恢复**：核对空状态、准备发送、流式输出、成功、失败、停止、重试或撤销；记录发送与停止按钮的切换、哪些控件被禁用、提示如何出现，以及草稿和附件是否保留。附件读取或上传若有独立的加载与失败状态，分别记录。
- **环境**：分别看首页与线程，在最小、窄／矮和宽窗口下检查折行、折叠、滚动和弹层裁切；核对浅色／深色、应用或系统支持的缩放与字体设置，以及不同语言下长文案是否仍可读、控件是否可达。
- **动效**：记录弹层进出、悬停及高度变化的时长、缓动和位移；区分无动效、按时间播放的过渡和随滚动变化的效果。

在现有验收记录中补充区域、触发步骤、环境、观察结果和证据路径。结论区分「已观察」（不等于 Compose 已验收）、「实测原版无此行为」和「未验证」（注明原因）；合成数据单独标注。第二轮换一个维度复查并记录新增状态；没有发现新状态不替代已有场景的验收证据。

## 下一轮建议顺序与证据要求

先做 P0-1 输入和发送快捷键，再做 P0-2 发送／停止／错误恢复。这两组优先防止误发、重复提交和丢草稿。随后验证权限、附件和焦点；主题及细分能力边界放后。每批只取一组，不并行扩展成整个 Composer 改造。

1. 独立采集原版实际可达状态，记清输入法、发送设置、初始草稿及动作顺序。无法复现的状态写“未验证”，合成数据写明注入与恢复。
2. 单独导出相同条件下的 Compose 状态；新的输入／发送状态不能直接套用只支持两个菜单的 `ComposerReplicaDumpTest`，需先确定对应导出用例和映射。
3. 另行运行只读证据的离线验收。几何按现有 1 CSS px 容差，图片差异记录；不改基准、放宽阈值或为了细小误差添加补偿。
4. 在完整 `jvm-app` 手动重复动作，保存截图、语义、请求／回调计数与草稿变化。IME 必须实际操作输入法；语义文本替换不能证明候选确认行为。发送和停止用例另备可控的本地测试响应，本轮菜单用的无效端点不能证明成功发送或停止路径。
5. 分别报告已有测试结果、独立导出、离线比对与完整窗口结果；构建后启动与 MCP reload 分开记。正常关闭临时窗口。

收口时只列计划，未启动上述下一轮验证。随后用户要求自动循环，已增加 [显式启动、有限轮次的回归入口](composer-cycle.md)，可先运行已有测试并按需接独立菜单导出／离线比较。真实输入法、原版 P0 状态基准和完整窗口等关卡仍待验证；不能把自动回归通过升级为整项验收完成。采集和离线验收继续独立，编译配置不动，自动提交不开。

首次 P0 自动回归：7 项 UI 用例通过，6 项 controller 用例中 2 项失败，涉及创建期间的草稿编辑与停止确认释放本地等待；循环在首轮停止，未进入第二轮。详见 [试跑记录](composer-cycle.md#首次试跑结果2026-11-21)。

后续已通过断点确认是测试同步假设过时：真实 `Dispatchers.Default` 附件预处理不受测试的 `runCurrent()` 等待。仅将两项测试改为等待实际进入创建／本地完成等待，保留业务断言；定向 2/2 通过。修复后两轮 P0 均为 UI 7/7、controller 6/6 通过，共 26 次执行，详见 [排查记录](composer-controller-regression.md) 与 [两轮结果](composer-cycle.md#修复后两轮-p02026-11-21)。已收口菜单、编译配置未改；采集与离线验收继续独立。原表所列的完整窗口与原版证据缺口仍保持待验收。

首轮 extended 已执行并在失败处停止：P0 13/13、P1 UI 6/6 通过，完整 Harness 替身连接 5/6 通过。唯一失败为欢迎页选择模型的辅助函数仍沿用旧菜单路径，无模型时当前界面直接打开模型列表，测试却点击仅在推理菜单内存在的入口；本轮只判断和记录，尚未修改测试。加号／权限／文件选择器回调已覆盖；后续桌面附件读取、能力、请求意图及附件材料化因停止而未运行，不能标记通过。详见 [extended 结果及原因](composer-cycle.md#首轮-extended2026-11-21)。

后续按要求只修正 `chooseLiveTestModel()` 的多余菜单点击，所有创建、发送和会话路由断言保留。定向 1/1 通过后，一轮 extended 全部 39/39 通过：完整 Harness 替身连接 6/6、桌面附件读取 1/1、附件格式化与材料化限制 2/2，以及菜单栈、能力和请求意图等阶段均已执行成功。详见 [修复及完整回归结果](composer-cycle.md#选择模型辅助函数修复2026-11-21)。已收口菜单和编译配置未改；采集与离线验收继续独立。附件测试覆盖 UTF-8 文件读取、元数据转义及数量／大小限制，原生选择器和完整窗口验收仍待补齐。

随后尝试完整 `jvm-app` 附件手动验收：应用启动及截图成功，但原生控制工具无法连接 Java 窗口，输入尝试也未生效；选择器打开／取消、文本选择／移除、超限提示及草稿保留均保持“未验证”。单次选择超过 8 个文件可能被选择器静默截断，目前仅为源码疑点。见 [手动验收阻塞记录](composer-attachments-manual.md)。未修改界面或编译配置。

后续通过 Compose MCP、现有 JVM 指针和按 PID 操作的原生输入恢复完整应用控制，手动完成原生选择器打开／取消、文本选择／移除，以及大小和累计数量超限后的草稿／附件保留。超限提示在加号悬停时显示；默认状态仅禁用发送。单次选 9 个静默截成 8 个已运行时确认，1000×680 下多附件显示溢出也已记录。详见 [控制恢复与实测](composer-attachments-manual.md#控制恢复与完整应用实测)。测试应用正常关闭，1178 项源码／构建输入散列无变化；原版采集、组件导出及离线比较未在本轮运行，自动循环未开启，不能据此宣称与原版完全一致。
