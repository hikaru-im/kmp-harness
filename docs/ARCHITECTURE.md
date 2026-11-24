# Git Settings 与 Thread Changes 架构边界（R0）

## 结论

原版 Git 偏好页与线程 Changes 面板是两种不同入口和职责：前者管理创建分支、提交及 Pull Request 的偏好，后者在已有线程工作区内提供变更/差异浏览工具。当前实测没有找到足以证明两侧应共用的专属 UI 组件。不得根据 Harness 的 Kotlin 类名或现有调用关系推导原版共享边界。

R0 中的“仅一侧存在”仅表示该组件在本次检查的两个目标界面中可见于一侧；不表示它在整个产品的另一处都不存在。

## 观测条件

| 项目 | 值 |
| --- | --- |
| 应用 | ChatGPT 桌面应用，版本 `26.1111.71704` |
| 页面 | `app://-/index.html`；设置 Git 页面及 Codex 线程的「变更」页签 |
| 主题与窗口 | light，CSS viewport `2554 × 1317`，DPR `1` |
| Locale | `zh-CN` |
| Git 页面环境 | 左侧设置导航；内容最大宽度 `768px`；Git 标题 28px / 33.6px |
| Changes 环境 | 线程工作区内的 docked panel，`role=tabpanel` 区域约 `1737 × 1269px`，面板顶部 y=44px |
| 证据方式 | 本机 CDP 只读查询 DOM、computed styles、矩形与可访问控件；鼠标 hover、键盘 Tab/focus 检查。未操作偏好值、开关、菜单或 diff 内容。 |
| 数据最小化 | 不记录线程文本、仓库路径、文件名、patch 内容、branch-prefix 或 prompt 值。Changes 面板来自当时可见的既有线程；没有据此假定它属于当前 Harness 项目。 |

> 上述窗口是本次现场观测值，不是跨设备基线。R1 应在两页各自注册可复现进入步骤，并另行校验匹配的窗口、主题与 DPR。

## 组件边界表

| 部件 | Git 设置页证据 | Thread Changes 证据 | R0 判定 |
| --- | --- | --- | --- |
| 页面/工作区入口 | 设置导航中的 Git 项，内容标题为 `Git` | 线程 dock 中的「变更」tab，`aria-selected=true`，`role=tabpanel` | **不同职责、不同容器；不共享页面入口** |
| 标题与导航 | 设置 rail + Git `h1`；内容容器 768px | Changes tab strip；tabpanel 随线程 dock 占用剩余工作区 | **不同**；未发现对应的共享标题组件 |
| 偏好表单行 | 分支前缀输入（224×36px）、合并策略选择、强制推送与草稿 PR 开关、diff 模式选择、提交与 PR 指令 textarea | 未在 Changes panel 中观察到偏好表单 | **仅 Git 设置页可见** |
| Changes 工具栏 | 无对应的 diff 工具栏 | 「变更」控件组约 194×32px；选项按钮 28×28px；另见展开全部差异及自动差异视图按钮，各 28×28px | **仅 Changes 可见** |
| 文件变更/patch 浏览 | Git 偏好内容不是仓库状态或 patch 工作区 | Changes tab 对应线程中的文件变更/差异面板；本次未保存其文件名或 patch 内容 | **仅 Changes 可见**；未与设置页表单混合 |
| 通用按钮外观 | 设置导航、合并策略、开关等为不同语义控件 | toolbar 使用圆形 icon action 与独立 tab | **尚无可证明的共用原子组件**；同为 button 标签不足以证明共用 |
| hover/focus | 分支前缀输入通过键盘获得 `:focus-visible`；强制推送开关可 hover | Changes tab 可 hover；展开全部差异按钮可经 Tab 到达并显示 focus ring | **交互各自可达**；状态视觉和角色不同，不能据此合并组件 |

## 原版证据摘要

Git 设置页可见 `分支前缀` 输入（父级右侧宽度 224px），以及合并策略「合并 / 压缩合并」、`始终强制推送`、`创建草稿 Pull Request`、diff 展示模式「内联 / 单独」和两项指令 textarea。输入高度 36px、圆角 10px；偏好页标题为 28px。只检查控件结构、标签、状态和几何，没有读取/保存输入值，也没有切换开关或策略。

Changes 通过线程中的「查看变更」入口打开。面板以 docked `aside` 及 `role=tabpanel` 挂在工作区；tab 为 `role=tab`、`aria-selected=true`、`tabindex=0`，尺寸约 238×32px。工具栏控件是 28×28px 圆形 icon action；键盘 Tab 可到达展开差异操作，显示 focus-visible ring。只检查 tab、工具栏和容器结构，没有展开/折叠差异、改视图、切换菜单或滚动到文件内容。

## 与当前 Harness 的关系

当前 Harness 实现中 `GitPatch` 被 Git 设置页面与 `GitChangesPanel` 调用。这是 Harness 自己的实现事实，不是原版复用 `GitPatch` 的证据。当前 R0 也没有从原版确认任一专属部件在两个页面共享了相同 DOM 结构、状态模型和 computed style。

因此 R1–R5 的实现边界应先保留独立页面入口：Git settings 仅容纳偏好表单；thread Changes 仅容纳变更浏览与 diff 操作。候选共享部件必须以两页并列 DOM、状态及视觉证据重新立项；没有证据时保留独立实现，不为追求抽象而提取共用组件。

## R1–R5 验收细化

- **R1 双场景与基线：** 分别登记 settings Git 与已有线程 Changes 的可复现 selector/进入步骤；保存同主题、窗口、DPR 下的 Harness 初始实现基线。线程入口需要选取可重复且内容不进入证据包的受控 fixture；不要复用本次随机可见线程作为长期 selector。
- **R2 共享原子组件：** 逐项列出候选组件的两侧 DOM、computed styles、rect、ARIA/状态和交互证据；仅当结构、职责和状态契约一致时共享。泛化 button 外观、同名、同标签均不构成证据。

  **R0 候选核对结果：** 对照文件变更行（`file-change-row`）、状态图标（`status-icon`）和增删行统计（`diff-stat`）。原版 Git 设置页只有偏好控件，未观察到与三项候选对应的仓库变更控件；Thread Changes 的观测仅确认变更/差异浏览区，未逐项采集候选证据。Harness 现有复用不是原版共享证据；本轮不抽取。R1 双场景配对与基线回归仍待验收。
- **R3 Git 设置页入口：** 将 Git 偏好表单从混合页面分离；保留设置导航及 Git 设置标题层级；验证输入、策略、开关和 textarea 状态。
- **R4 Thread Changes 入口：** 将变更 tab、toolbar、文件状态与 patch 展示保留在独立的 thread dock/panel 入口；验证 panel 布局、可达交互与空/加载/失败状态。
- **R5 清理与回归：** 移除仅在 R1–R4 后确认冗余的旧混合实现；保留没有证据可共享的局部组件。分别运行两场景的结构、交互、主题、窗口和差异基线验收，并报告未覆盖项。

## 未决项

- 本轮没有对多种窗口宽度、dark theme、窄 panel、菜单展开、文件选择、多个 staged/unstaged 状态或失败状态做对比；这些状态留给 R1 基线和后续场景覆盖。
- Thread Changes 是已有线程的临时现场入口；稳定、非敏感的受控线程 fixture 与重入路径尚未登记。
- “仅一侧存在”是目标页比较结果，不是全产品静态组件清单。
