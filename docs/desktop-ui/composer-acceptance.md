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

## Composer 状态覆盖账本

账本行按可复现的状态族组织；原子操作与边界条件见上方探索清单。每个关卡独立判断：`PASS` 仅表示该行该列已有证据；`DIFF-ACCEPTED` 必须保留差异与接受理由；`PENDING` 和 `BLOCKED` 不得算作完成。`N/A` 只用于有证据确认不适用或原版不存在的状态。构建产物可能被清理，结论与证据索引须同时保存在本文件或长期参考文档中。

| ID | 状态族 | 原版采集 | Compose 证据 | 离线比较 | 完整窗口 | 汇总结论 | 关联任务 / 证据 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| C-ADD-01 | 首页加号按钮与建议面板：默认、悬停、键盘打开/关闭 | PASS，HARNESS-78 实测 | PASS，组件导出与 40/40 组件回归 | PASS，strict 几何与像素报告 | N/A，HARNESS-78 限定组件范围 | CLOSED | HARNESS-78；本文件“首页加号建议面板”与 `build/replica/composer-add-h78-rVGQrQ/` |
| C-MODEL-01 | 模型与推理强度菜单：选择过渡、重开、合成空等级 | PASS，浅色主题已实测；空等级标 synthetic | PASS，组件/交互回归 | DIFF-ACCEPTED，保留差异见上文 | PASS，24 份状态记录；限当前测试模型与浅色 | CLOSED，接受差异已记录 | 本文件“模型与推理强度菜单：本轮收口”及所列证据 |
| C-INPUT-01 | 输入、换行、粘贴、Enter/Shift+Enter/⌘+Enter、真实 IME | PENDING；真实中文输入法候选路径未完成 | PASS，已有交互用例；仍需针对缺口补证 | PENDING | PENDING；语义文本替换不算 IME 验证 | OPEN | HARNESS-86；现有交互测试见下方入口 |
| C-SEND-01 | 提交去重、发送中编辑/停止、成功/失败恢复、草稿与重试 | PENDING | PASS，controller 与交互回归覆盖部分路径 | PENDING | PENDING；需可控本地响应，不连接真实 provider | OPEN | HARNESS-87；[controller 排查记录](composer-controller-regression.md) |
| C-PERM-01 | 权限弹层：默认/悬停/选中、重开、会话隔离及弹层切换 | PASS，默认几何及部分交互已采 | PENDING，当前对齐任务仍在处理中 | PENDING | PENDING | OPEN | HARNESS-82；本文件权限覆盖差异 |
| C-ATTACH-01 | 附件选择/取消/移除/多选/超限/错误与草稿保留 | PENDING；原版场景仍未采集 | PASS，Harness 材料化和桌面读取测试；原生选择器有阻塞记录 | PENDING | BLOCKED，原生窗口交互仍未验证 | BLOCKED | HARNESS-81、HARNESS-85；[附件参考](composer-attachments-reference.md)、[手动阻塞记录](composer-attachments-manual.md) |
| C-DRAFT-01 | 编辑重发、切会话/主机、断连重连时的草稿与偏好 | PENDING；需补对应原版路径 | PASS，已有 controller 与替身连接测试覆盖部分路径 | PENDING | PENDING | OPEN | HARNESS-79 探索记录；逐项按本账本补证 |
| C-CAP-01 | 无模型、模型能力变化、忙碌及禁用项边界 | PENDING；合成能力和真实供应商能力分开记录 | PASS，显示/能力逻辑测试；合成态须保留标记 | PENDING | PENDING | OPEN | HARNESS-79 探索记录；已有模型菜单收口范围不重复开票 |
| C-LAYOUT-01 | 首页/线程、窄矮窗口、深色主题、缩放与弹层裁切 | PENDING；现有原版基准仅覆盖部分环境 | PASS，已有多尺寸与双主题布局测试 | PENDING | PENDING；完整应用只核验过部分窗口条件 | OPEN | HARNESS-79 探索记录；见 [参考状态矩阵](reference/state-matrix.md) |

### 新增任务

以下两项已加入 Kaneo；其余缺口沿用已有任务 HARNESS-79、HARNESS-81、HARNESS-82、HARNESS-85，不另建平行任务：

- **HARNESS-86 Composer P0-1：输入、IME 与提交快捷键验收**：完成原版采证、Compose 导出、离线比较和真实输入法/完整窗口核验；不连接真实 provider。
- **HARNESS-87 Composer P0-2：发送、停止与错误恢复验收**：完成提交去重、停止与失败恢复路径的原版和 Harness 验收；使用可控本地响应。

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

## Composer 区域探索 pass 1（HARNESS-79）

日期：2026-11-22。仓库的 [AGENTS.md](../../AGENTS.md) 要求用 Kaneo 与本目录文档跟踪，不建立根目录平行 `TODO.md`／`STATES.md`；本轮登记为 HARNESS-79，以下记录承担 pass 1 状态账。只做原版观察与可逆状态输入，没有改 Compose。

环境为本机 Codex CDP 页面 `app://-/index.html`、浅色、2554×1317 CSS px、DPR 1、`zh-CN`。模板压缩包中的 `explore.mjs` 不在仓库，且所需 `puppeteer-core` 未安装；其 `--click` 会遍历并点击区域内所有可用控件。由于发送按钮当时可用，本轮改用仓库的本机 CDP 通道，只对已知加号、权限和模型入口作定向点击，不点发送或菜单业务项。

| 区域／状态 | pass 1 实测 | 状态与 scenario |
| --- | --- | --- |
| Composer 空白外观 | 初始布局约 736×98 px；编辑器 712×40 px；加号 28×28 px、权限入口 73×28 px、模型／强度入口约 147×28 px、发送按钮 28×28 px。发送按钮在空白字符编辑器状态仍可用。 | 已观察；没有把带空白字符的编辑器记作可复用的纯空基准。 |
| 输入与布局 | 在编辑器里插入合成文本并测量：单行 26 字符时高 40 px；4 行时高 80 px；1200 个无空格字符时高 260 px；32 行时可视滚动容器高 320 px、scrollHeight 640 px、scrollTop 318 px，Composer footer 高 356 px。测试前唯一编辑器内容是 1 个空白字符；测试结束后逐字恢复（相等断言通过），内容本身未输出或保存。 | 已观察，合成输入；CDP `insertText` 不等同于真实粘贴或 IME。 |
| 加号建议面板 | 点击加号打开 736×320 px 面板，位于按钮上方；界面含文件和文件夹、附加 Claude、项目／目标、计划、绘图及插件相关项。默认第一行有背景高亮，点击空白区域关闭；空白点击后焦点落在页面主区域。 | 面板及 hover 的既有基准见 [HARNESS-78 记录](composer-add-menu-acceptance.md) 与 `scripts/replica/composer-add.selectors.json`；本轮不重复建立菜单实现。 |
| 权限面板 | 打开后约 298×204 px，含请求批准、帮我批准、完全访问权限、自定义四项；入口显示当前为 `自定义 (config.toml)`。只打开和关闭，没有切换权限。 | 新增 [权限菜单 selector recipe](../../scripts/replica/composer-exploration.selectors.json)，覆盖 default／hover；selector 结构校验通过，但组件导出因 `Visibility observation timed out` 失败，不能算截图验收通过。 |
| 模型／强度面板 | 打开后当前视口可见区域约 254×96 px；显示 `6.2 Sol · Codex`、当前高档（5 档中的第 3 档）及模型列表。只打开和关闭，没有选择模型或改变档位。 | 已观察；已有 [模型／强度 selectors](../../scripts/replica/selectors.json)，本轮未改变选择。 |
| 文件附件 | 加号菜单首行“文件和文件夹”打开 macOS 原生文件选择器 sheet。CDP 未收到 `Page.fileChooserOpened`；通过 macOS Accessibility 的 Command-Shift-G 定位 fixture 目录，Command+A 选中 4 项（图片 `image.png`、文本 `note.txt`、Python 文件 `sample.py`、长文件名 `.md`），辅助使用树确认 4 个文件行均已选中。四项同时进入 Composer：滚动区 736×130 px，`overflow-x:auto`，`scrollWidth=clientWidth=736`、`scrollLeft=0`；三个文档卡片各 160×122 px，图片卡片 122×122 px。长文件名标签宽 124 px、scrollWidth 645 px，使用省略号截断。另以唯一合成文本文件探测附件数量，累计 12、32、64、100、101、128、256 项均全部接受，未见拒绝或提示；256 项时滚动区内容宽 43024 px。编辑器始终保持空白字符；最后逐项移除所有附件，确认清空。 | **已观察**：已实测四种原始 fixture 同时添加／移除、长名称截断及当前窗口下无横向溢出；附件数至少可达 256，未触达精确上限。该数量测试只覆盖小型文本文件且未发送。新增 `composer-attachment-card` selector scenario；fixture 需先经原生选择器无障碍操作准备，组件截图导出尚未验证。 |
| 键盘与其他流程 | CDP Tab 将焦点从编辑器移到加号；该次 Enter 没有观测到菜单打开，随后 Escape 将焦点带回编辑器。Space、Shift+Tab、真实 IME、真实粘贴、拖放、任务运行、发送／停止／失败恢复均未验证。菜单行 computed transition 为 0s；弹层进出时长未测。 | 键盘结果只代表本次 CDP 注入；真实键盘路径仍待确认。没有触发发送或后端请求。 |
| 环境 | 只观察浅色、2554×1317、DPR 1、中文界面。 | 暗色、窄／矮窗口、系统缩放和其他语言未验证。 |

探索期间编辑器的 accessible label 从「随心输入」变为「和 Codex 一起工作」；原因未确认。没有显式触发发送按钮，也没有尝试删除或切换任何会话；结束时四种原始 fixture 和 256 个数量探测文件均已从 Composer 移除，弹层关闭，编辑器原有空白字符恢复。数量上限没有在 256 项内触达，且没有测试发送／后端限制。权限菜单的组件截图导出仍受当前 CDP 页面可见性观察超时阻塞，因此本轮是带明确未验证项的第一轮探索记录，不等于 Composer 全面验收完成。

### 探索轮次

| 区域 | 轮次 | 覆盖维度 | 新增 selector scenario | 收敛状态 |
| --- | --- | --- | --- | --- |
| composer | 1 | 输入长度／换行／滚动、工具栏弹层、四种附件 fixture 同时添加／移除与长文件名截断、累计 256 个合成文本附件、Tab／Escape／外部点击、浅色当前视口、行 transition | `composer-permissions-menu`（截图导出阻塞）、`composer-attachment-card`（需先用无障碍添加 fixture；截图导出未验证） | 未收敛；附件精确上限／发送限制、超窄窗口溢出、IME、真实键盘及环境矩阵仍未验证 |
| composer | 2 | 浅色根 token、权限菜单默认态、两个窄视口的空编辑器和工具栏、暗色媒体偏好探测 | 无；仅本地使用默认态临时 recipe，不改受版本控制的双状态契约 | 部分补齐；真实暗色、悬停、附件卡片和发送相关路径仍未验证 |
| composer | 3 | 9 种空布局尺寸、三份本机文件 fixture、附件卡片 default／hover、375／320 px 横向滚动可达性、移除后恢复 | 本机临时 recipe 导出一张长文件名卡片的 default／hover | 本组完成；仅 CDP 模拟桌面视口，真实原生窗口缩放及其他未验证项仍按下文保留 |

## Composer 区域探索 pass 2（HARNESS-79）

日期：2026-11-22。同一本机 Codex CDP 页面，中文界面、DPR 1。仅采集原版；没有切换权限或发送消息，也未修改 Compose、运行 Compose 导出或做离线比对。

| 场景 | 结果 | 本机证据（`build/`，不随 Git 分发） |
| --- | --- | --- |
| 浅色根样式变量 | 导出 1,631 个非空根 CSS 自定义属性，是整页库存，不等于 1,631 个 Composer token。与 Composer 相关的实测例子：`--composer-background-color` 为 `rgba(255, 255, 255, 0.96)`，`--color-background-composer-surface` 为 `rgb(255, 255, 255)`，`--opacity-composer-placeholder` 为 `.5`；按钮尺寸变量保留原式 `calc(.25rem * 7)`。 | [token JSON](../../build/replica/composer-exploration-pass2-20261122/codex-light-tokens.json) |
| 权限菜单，浅色默认态 | 点击权限入口打开，目标行无 hover、focus 或 focus-visible，最后按 Escape 关闭。面板 298×204.25 CSS px，圆角 20 px、内边距 4 px；四个选项各约 290×42.56 px，字号 13 px，内边距 5×8 px。未点击任一权限项。 | [组件 JSON](../../build/replica/composer-exploration-pass2-20261122/permissions-menu-default-light/component.json) · [组件截图](../../build/replica/composer-exploration-pass2-20261122/permissions-menu-default-light/composer-permissions-menu-default.default.png) · [临时 recipe](../../build/replica/composer-exploration-pass2-20261122/permission-default-selectors.json) |
| 权限菜单 hover | 原双状态 recipe 重试仍报 `State hover was not reached in isolation`。默认态导出不代表 hover 通过；没有强制伪类或放宽判定。 | [现有 selector recipe](../../scripts/replica/composer-exploration.selectors.json) |
| 768×900、375×812 窄视口 | 以空编辑器观察：Composer 外框分别为 391×98、287×98 CSS px，编辑器分别为 367×40、263×40 CSS px。两档权限入口均只显示图标，模型／强度仍有文字，加号和禁用的发送按钮可见，工具栏未换行或出现可见重叠。375 px 时侧栏列表不再显示，只剩左侧图标栏；两档的可用宽度不只由 Composer 决定。未定位切换断点，也未验证长草稿、多附件、弹层或单独的低高度条件。 | [768 尺寸](../../build/replica/composer-exploration-pass2-20261122/viewports/codex-light-preference-narrow-768x900.json) · [375 尺寸](../../build/replica/composer-exploration-pass2-20261122/viewports/codex-light-preference-narrow-375x812.json) |
| 2554×1317 暗色媒体偏好 | CDP 将 `matchMedia('(prefers-color-scheme: dark)')` 置为 `true`，但页面根元素的 computed `color-scheme` 仍为 `light`，截图仍是浅色。未切换应用主题；这不是暗色截图或暗色 token 基准。 | [暗色偏好探测 JSON](../../build/replica/composer-exploration-pass2-20261122/viewports/codex-dark-preference-wide.json) |

两档窄视口均为桌面渲染器的 CDP 模拟，不是原生窗口缩放或移动端。视口和媒体覆盖已清除，复查恢复为 2554×1317、DPR 1、浅色。视口 PNG 保留在本机证据目录；底部裁带仍可能带入侧栏／会话上下文，不用作组件像素基准。既有页面错误不计入本轮发送或失败恢复证据。

仍待验证：真实键盘的焦点顺序、IME 候选确认、系统粘贴、发送快捷键；隔离测试会话接可控本地响应后的发送／停止／失败恢复；附件卡片截图及窄窗的附件溢出；实际暗色、独立低高度、缩放和其他语言。当前没有合适的隔离发送会话与本地响应，不在活动配置中发消息；没有把 CDP 文本注入当成真实 IME 或粘贴。

## Composer 区域探索 pass 3（HARNESS-79）

日期：2026-11-22。通过本机 Codex CDP 采集；DPR 1、浅色。仅做视口模拟、测试 fixture 拖放和组件观察；没有向模型发送内容，也未修改 Compose。

| 场景 | 结果 | 本机证据（`build/`，不随 Git 分发） |
| --- | --- | --- |
| 空 Composer 布局矩阵 | 覆盖 2554×1317、1440×900、1024×768、768×900、600×800、375×812、320×640、1440×480、375×480。空 Composer 高均为 98 px；宽度随中心内容列变化（736、647、391、512、287、232 px）。检测到的加号／权限／模型控件边界无相交。320 px 时权限入口收为图标；375×480 矮窗口截图中权限／模型入口均呈图标。375×480 的空 Composer 为 287×98 px。 | [320×640](../../build/replica/composer-layout-attachments-20261122/layout-matrix/minimum-320x640.png) · [375×480](../../build/replica/composer-layout-attachments-20261122/layout-matrix/short-375x480.png) · [1024×768](../../build/replica/composer-layout-attachments-20261122/layout-matrix/desktop-1024x768.png) · [尺寸 JSON](../../build/replica/composer-layout-attachments-20261122/layout-matrix/minimum-320x640.json) |
| 附件布局 | 用 CDP `Input.dispatchDragEvent` 添加 3 个本机 fixture（`sample.txt`、`file-01.txt`、长文件名 Markdown）。Composer 高增至 228 px，单卡 160×122 px；三卡在宽视口并排。375×480 仍完整容纳 287×228 px Composer，控件边界无相交。视口是桌面渲染器 emulation，不代表原生窗口 resize。 | [宽视口](../../build/replica/composer-layout-attachments-20261122/layout-attached/wide-reference.png) · [375×812](../../build/replica/composer-layout-attachments-20261122/layout-attached/mobile-375x812.png) · [320×640](../../build/replica/composer-layout-attachments-20261122/layout-attached/minimum-320x640.png) · [375×480](../../build/replica/composer-layout-attachments-20261122/layout-attached/short-375x480.png) |
| 长文件名卡片 default／hover | 通过真实 CDP mouse 状态导出，两种状态均满足隔离断言。卡片 160×122 px、圆角 10 px、背景 `rgb(246, 246, 246)`；文件名 12 px／16 px 行高、可用宽 124 px 并截断。hover 显示右上角移除按钮；default 不显示。 | [组件 JSON](../../build/replica/composer-layout-attachments-20261122/attachments/card-capture/component.json) · [default](../../build/replica/composer-layout-attachments-20261122/attachments/card-capture/composer-long-attachment-card.default.png) · [hover](../../build/replica/composer-layout-attachments-20261122/attachments/card-capture/composer-long-attachment-card.hover.png) |
| 附件行横向可达性 | 375 px 时滚动容器 clientWidth 287、scrollWidth 520；320 px 时分别为 232、520，均为 `overflow-x:auto` 且隐藏滚动条。向右滚动后 `scrollLeft` 分别到 233／288 px，第三张长文件名卡片完全进入可视区域；向左滚动回到 0。 | [375 未滚动](../../build/replica/composer-layout-attachments-20261122/attachments/scroll/width-375-before-scroll.png) · [375 滚动后](../../build/replica/composer-layout-attachments-20261122/attachments/scroll/width-375-after-scroll.png) · [320 未滚动](../../build/replica/composer-layout-attachments-20261122/attachments/scroll/width-320-before-scroll.png) · [320 滚动后](../../build/replica/composer-layout-attachments-20261122/attachments/scroll/width-320-after-scroll.png) · [375 滚动 JSON](../../build/replica/composer-layout-attachments-20261122/attachments/scroll/width-375-after-scroll.json) |
| 清理与权限边界 | 逐张通过 Composer 移除控件清理 fixture；确认移除按钮计数为 0、编辑器恢复为原始换行状态、Composer 回到 736×98 px，CDP viewport／媒体覆盖也已清除。尝试系统辅助访问快捷键时弹出 Claude 的屏幕录制／辅助访问权限请求；没有替用户授予权限，也没有继续通过 Accessibility 操作文件选择器。附件采集使用 CDP 文件拖放完成。 | [清理后截图](../../build/replica/composer-layout-attachments-20261122/attachments/after-cleanup.png) · [恢复状态 JSON](../../build/replica/composer-layout-attachments-20261122/attachments/after-cleanup.json) |

当前证据确认：窄宽下附件卡片会被视口裁切，但滚动容器可通过横向滚动访问全部卡片；不要把“初始可见”误记成“附件丢失”。系统权限请求没有接受；原生文件选择器的最终关闭状态未独立确认。Pass 3 已完成本轮布局和卡片补验，但 HARNESS-79 仍有真实键盘／IME、发送与恢复、实际暗色等未验证项；未运行 Compose 导出或离线比对。

## Composer 区域探索 pass 4（HARNESS-79）

日期：2026-11-22。原版 Codex，中文界面、浅色、2554×1317 CSS px、DPR 1。CDP 用于读 DOM 和采集，macOS System Events 驱动真实按键。未修改 Compose、未执行 Compose 导出或离线比对，也未向真实模型发送消息。

| 场景 | 结果 | 本机证据（`build/`，不随 Git 分发） |
| --- | --- | --- |
| 真实键盘焦点 | 编辑器按 Tab 后焦点在加号；在加号上按 Enter 打开「文件和文件夹」菜单；Escape 关闭菜单，焦点回到可编辑区。Enter 并未发给编辑器，不作为发送快捷键证据。 | System Events 操作、CDP 焦点及菜单状态检查 |
| 真实中文 IME | 输入 `nihao`，编辑器收到了 `compositionstart`、逐步 `compositionupdate`；用空格确认后收到 `compositionend`（`你好`），文字留在草稿。清除测试文字后，编辑器恢复空白，发送按钮的 `aria-disabled` 为 `true`。未验证回车确认候选，也未改动系统剪贴板。 | [输入事件 JSON](../../build/replica/composer-exploration-pass4-20261122/ime-keyboard/confirmed-pinyin-space.json) · [Composer 截图](../../build/replica/composer-exploration-pass4-20261122/ime-keyboard/confirmed-pinyin-space.png) |
| 同路径附件 | 将同一 `sample.txt` 放进同一次拖放，或分两次拖入，普通文件卡片均只有一张。只确认同一路径，未验证不同目录里的同名文件。 | [单批 JSON](../../build/replica/composer-exploration-pass4-20261122/attachments/qa-cdp-confirmed-duplicate-batch.json) · [两次拖入 JSON](../../build/replica/composer-exploration-pass4-20261122/attachments/qa-cdp-confirmed-duplicate-separate.json) |
| 目录、图片与二进制 | 拖入 `count/` 后显示单张带「文件夹」副标题的卡片，没有展开成子项。有效 32×20 PNG 显示为图片预览卡片，`.bin` 任意字节文件显示为普通文件卡片。无提示或 alert。没有检查目录或图片的发送／材料化行为。 | [目录截图](../../build/replica/composer-exploration-pass4-20261122/attachments/qa-cdp-confirmed-directory-drop1.png) · [有效 PNG 截图](../../build/replica/composer-exploration-pass4-20261122/attachments/qa-cdp-confirmed-png-drop1.png) · [二进制截图](../../build/replica/composer-exploration-pass4-20261122/attachments/qa-cdp-confirmed-binary-drop1.png) |
| 拖放数量采样 | 同一批本机小文本 fixture 拖放 8 个和 9 个，分别产生 8 张和 9 张卡片，无提示。排除该路径的固定 8 项上限，但不是精确最大值；不替代先前原生选择器 9 选 8 的实测，因为输入路径不同。 | [8 项 JSON](../../build/replica/composer-exploration-pass4-20261122/attachments/qa-cdp-confirmed-count-8.json) · [9 项 JSON](../../build/replica/composer-exploration-pass4-20261122/attachments/qa-cdp-confirmed-count-9.json) |
| 异常 PNG fixture | 文件 checksum 无效仍出现空白图片卡片，DOM 暴露 1×1 图片；没有 toast／alert。仅为损坏 fixture 的观察，不推断其它图片解码错误、可发送性或具体降级策略。 | [截图](../../build/replica/composer-exploration-pass4-20261122/attachments/qa-cdp-confirmed-malformed-png-drop1.png) · [JSON](../../build/replica/composer-exploration-pass4-20261122/attachments/qa-cdp-confirmed-malformed-png.json) |

附件初测的通用 selector 漏掉了图片和目录，故不沿用那次的总数断言。后续通过移除标签、各类 surface、图片元素和截图重新核对；所有确认批次后编辑器为空、附件和 surface 计数为零。最终 viewport 为 2554×1317、DPR 1、浅色。早期错误的 1×1 PNG 不用于有效图片结论；确认过的损坏 fixture 结果另列如上。

发送链路仍待原版实测。现有 Harness 组件／替身连接测试可以观察状态与调用，但不能证明原版的请求、流式回包、停止或失败恢复。未确认原版接入可控本地响应，不在当前配置下试发。

## Composer 区域探索 pass 5（HARNESS-79）

日期：2026-11-22。继续只做原版界面观察，不改 Compose 或 provider settings。

| 场景 | 结果 | 本机证据（`build/`，不随 Git 分发） |
| --- | --- | --- |
| IME 回车 | 在确认仍有活跃 composition 后才按一次 Return；`keydown` 的 `isComposing=true`，随后 `compositionend` 提交的是字面 `nihao`，未转成中文候选、未插入换行，文字仍留在编辑器，未发送。清除后复核编辑器为空、附件为零、发送按钮 `aria-disabled=true`。这只记录当时回车收尾结果，不能证明候选列表中回车选中的行为。 | [结果与观测边界 JSON](../../build/replica/composer-exploration-pass5-20261122/ime-enter-result.json) · [按回车后 Composer 截图](../../build/replica/composer-exploration-pass5-20261122/ime-enter-confirmed.png) |
| hy4flash 模型发送 | 用户允许以 hy4flash 测试；但项目默认 Harness `settings.yaml` 未找到该 model route，现有原版 Codex CDP 页也未显示此模型。未读取 credential 文件、未改 provider 配置、未发送请求。完整窗口的发送／流式／停止／失败恢复仍待 hy4flash 在本机 Harness 现有配置中可用后再测。 | 当前环境检查；没有发送证据 |

一次未激活目标应用的 guarded 探测在按 Return 前中止，并留下重复的事件监听器；成功采样 JSON 的重复事件已在摘要证据中合并，不把重复监听计作重复输入。原版 Codex 被短暂置前以便实际按键，测试后恢复原先的 Claude 前景。视口仍为浅色、2554×1317、DPR 1。

## Composer 区域探索 pass 6（HARNESS-79）

日期：2026-11-22。启动完整 `jvm-app` 使用独立 `/tmp` build dir 和本机 Harness 配置；没有改 Compose 源码。本机 `~/.harness/settings.yaml` 在先前步骤中新增 `workbuddy/hy4flash-free` route（`maxTokens: 512`、仅文本、支持及默认 reasoning 标记为 `high`），保留 provider 的默认模型 `auto/gpt-6.1-sol`。凭据值未读取或记录。

| 场景 | 结果 | 本机证据（`build/`，不随 Git 分发） |
| --- | --- | --- |
| route 与模型菜单 | 配置 route 可读取本机 `http://127.0.0.1:3425/v1` 的模型目录；Harness 模型菜单显示 `Hy4 flash`，选择后 Composer 仍显示所选 `Hy4 flash`。没有发送 prompt，故“目录有模型／UI 可选”不代表已经成功连接生成端点。 | [Harness 初始界面](../../build/replica/composer-exploration-pass5-20261122/harness-screen.png) · [模型菜单](../../build/replica/composer-exploration-pass5-20261122/harness-model-menu.png) · [模型已选](../../build/replica/composer-exploration-pass5-20261122/harness-hy4flash-selected.png) |
| reasoning 选择 | 静态链路核对确认本机 YAML 被 codec 解析为 `Supported([high], default=high)`；没有持久化 discovered catalog 覆盖该档位。`KoogModelCatalog` 将 `high` 放入 reasoning efforts，桌面设置读取和 `ProviderModel` 映射保留该列表，Composer 将它作为唯一可选档位。初始显示「默认」的原因另有其处：`DesktopProviderModel`／`ProviderModel` 没有 default-effort 字段，故 `defaultReasoningEffort: high` 未传到 Composer 的选中状态，后者从 `null` 开始。复测中，macOS hit-test 命中 enabled 的 `AXSlider`（范围 `0..1`，无 action names）；`AXIncrement`、`AXPress` 和设置 `AXValue=1` 均返回成功，但读回仍为 `0`，截图仍显示「默认」。随后对滑块右端执行一次系统指针点击，界面更新为「高」，模型仍为 Hy4 flash。结论：实际控件可选 high；AX action / value bridge 未能驱动或读回 Compose 状态，尚未定位其根因。没有发送请求。 | [配置后 Composer](../../build/replica/composer-exploration-pass5-20261122/harness-hy4flash-configured.png) · [reasoning 菜单](../../build/replica/composer-exploration-pass5-20261122/harness-hy4flash-effort-menu.png) · [指针点击后显示 high](../../build/replica/composer-exploration-pass6-20261122/hy4-high-selected.png) |
| 发送／停止／失败恢复 | 未发送任何模型请求；没有收到流式响应，也没有触发停止或恢复路径。 | 没有请求证据；上述界面截图证明的是选择状态，不是生成链路 |

测试 Harness 窗口已关闭；Amper 退出时报告清理超时，但随后核对确认本轮 jvm-app 与 Hot Reload 相关进程均已停止，Claude 已恢复前景。Compose Hot Reload MCP 未连接。原版 Codex 的 IME 结果仍仅限 pass 5 所记；本 pass 不改变该结论。无模型请求。

档位诊断的定向 JVM 测试：`ComposerPresentationTest` 9/9、`KoogModelCatalogTest` 6/6、`ComposerEffortIntentInteractionTest` 1/1 通过。最后一项仍未覆盖把唯一显式档位 `high` 点选出来；该行为已在 pass 6 完整窗口中由指针操作确认，见上方截图。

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

## 已采集差异对齐（HARNESS-81 / HARNESS-82）

2026-11-22 起跳过剩余未探索清单，仅对已有原版证据的差异做实现对齐。已收口的模型／推理菜单与 Hy4Flash 无障碍问题不改。

| 项目 | 实现与验证 | 证据边界 |
| --- | --- | --- |
| HARNESS-81：文档附件卡片与窄窗滚动 | 编辑器上方采用单行横向滚动；卡片 160×122 dp、圆角 10 dp，文件名区域 124 dp，使用 12 sp／16 sp 单行省略。移除按钮在悬停和键盘聚焦时可见；触摸时首次点按卡片主体任意位置只显示移除按钮，第二次点按已显示的按钮才移除附件；横向滑动不会显示按钮，仍可滚动。JVM 测试验证 232／287 dp 两档下 Composer 高度均增加 130 dp，滚动后末张卡的 160 dp 全宽可见。 | 原版参考见 pass 3。测试检查 Compose 卡片局部取样与控件 alpha，不是同屏像素对比；未实现原版文件内容预览。附件数不设固定上限；选择时限制合并后的元数据，提交时限制材料化后的累计字节和字符。 |
| HARNESS-82：权限面板默认态几何 | 宽度 298 dp，标题 290×26 dp，选项目标高度 42.5 dp。DPR 1 下按行边界累计取整，避免四行分别向上取整；面板高度测试按 1 CSS px 容差对比原版 204.25 px。 | 原版参考见 pass 2。未改权限选项或交互语义；本次没有验证原版 hover／暗色。 |

[附件卡片交互测试](../../apps/shared/test@jvm/im/hikaru/harness/client/app/ComposerAttachmentReplicaInteractionTest.kt)与[权限面板几何测试](../../apps/shared/test@jvm/im/hikaru/harness/client/app/ComposerPermissionPopupGeometryTest.kt)合计 5/5 通过，另有 6/6 项附件控制器和材料化测试通过。本轮没有重采集原版、运行严格离线像素比较或重启完整应用；没有发送模型请求。
