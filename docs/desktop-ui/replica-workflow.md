# 桌面 UI 复刻工作流

原版采集、Compose 导出和离线验收是三个独立步骤。以下命令从项目根运行，使用 Node 22+ 和本仓库的 `./kotlin`。复刻样本和报告放在 `build/replica/`；需要长期保留时另存一份。

当前验收状态见 [Composer 验收记录与后续清单](composer-acceptance.md)。2026-11-21 模型／推理强度菜单按现有交互结果收口，剩余差异保留记录，不再调像素；以下操作方法继续用于后续独立验收。

[有限轮次验收入口](composer-cycle.md) 可在已交办任务内按需启动，串行运行测试、导出与独立比较，失败／DIFF／超时结束本次脚本运行。它不采集原版、不自动修复界面，也不将人工关卡标为通过；agent 可读报告后自主修复并用新目录重验，不因单次退出而停止整个任务。完整应用验证仍保持独立。

## 任务推进与自主决策

每项工作依次读当前 Kaneo 任务、相关验收记录和证据，补齐缺失采集，修改当前范围，运行定向验证并读取本轮报告；不通过则定位原因、修复再验。已有任务授权覆盖范围内的多轮采证、修复和重验，不必每步询问是否继续，也不表示开启文件监听或后台常驻循环。

事实依次取自当前目标版本的实测 spec／tokens、行为记录和参考资料、实时原版查询。查不到时，仅对可回滚决策采用最保守默认方案，记录问题、选择、理由与回滚方式后继续；未经实测的像素、动画等数值仍标「待验证」，不写成 spec。非阻塞问题附默认方案记录，不等待答复；未答复不等于高风险操作获准。同一验收项已换三种实质不同方案仍失败，记录证据、尝试与原因并标记阻塞，继续其他独立已交办任务，不做无意义重试。涉及凭据、费用、账号、不可逆操作、真实用户数据删除，或事实矛盾无法核实时，只暂停相关工作等待确认。

任务与状态沿用 Kaneo；命令、报告摘要、行为与证据索引写入 `docs/desktop-ui/` 对应参考文档或验收记录（Composer 使用 [现有清单](composer-acceptance.md)）。这两处承接模板 `TODO`／`PROGRESS` 的任务与进度、`DECISIONS` 的选择与回滚、`QUESTIONS` 的问题与默认方案，不新建根目录平行账。开始、推进和完成时同步任务状态；完成按实际验收范围与报告判定。提交遵循既有明确授权及任务粒度，未授权不提交，绝不自动 push 或创建 PR。

### 状态覆盖账本

每个有可复现输入和判定条件的 UI 状态或状态过渡，都在所属验收记录的覆盖账本中登记；Composer 的唯一账本是 [Composer 交互覆盖盘点](composer-acceptance.md#composer-状态覆盖账本)。账本用于索引证据和暴露缺口，不复制 Kaneo 的任务状态，也不替代测试报告。

每行至少记录稳定 ID、状态/触发步骤、原版证据、Compose 证据、离线比较、完整窗口核验、汇总结论、关联 Kaneo 任务和证据路径。四个证据关卡分别标为 `PASS`、`PENDING`、`BLOCKED` 或 `N/A`；离线结果另可标 `DIFF-ACCEPTED`，并写清接受理由和剩余差异。汇总结论为 `OPEN`、`BLOCKED` 或 `CLOSED`：任一必需关卡待补则为 `OPEN`，必需关卡受阻则为 `BLOCKED`，所有适用关卡均通过、明确接受差异或有证据标为不适用后才为 `CLOSED`。`PASS` 只对该列、该状态有效；代码存在、单元测试通过、probe 导出或一张静态截图都不能单独关闭状态。

探索发现新状态时，先登记账本行，再补可复现 selector/scenario 和 Kaneo 任务；归入已有任务时复用其编号，不另建重复票。每次采证、实现或验收后更新证据路径及各关卡，不得把未观测值推断为原版事实。被阻塞项记录阻塞原因、已经完成的关卡和解除条件；实测原版无此行为标为 `N/A` 并附证据。

## 设置与审查面板的页面级对齐

下列编号对应工具包的 R/P 阶段，不是 Kaneo 票号。现有的[设置导航测量](reference/settings-navigator-measurement-2026-10-06.md)、[通用表单组件](../../apps/shared/src/im/hikaru/harness/client/page/SettingsFormComponents.kt)和 [Worktrees 验收](git-worktrees-page-readiness-2026-10-08.md)是起点，不代表当前版本的页面级对齐已完成。[差距矩阵的 SET-26 至 SET-28](../ui-migration-gap-matrix.md)区分 Git 偏好、Worktrees 与本地环境；这里的「环境」指设置里的 `local-environments`，不是 [Projects 入口](projects-local-implementation-contract-2026-10-07.md)。

| 阶段 | 任务与验收 |
| --- | --- |
| R0 | 在同一原版版本、主题及可比窗口条件下，对 Git 设置与线程侧栏「审查」做 CDP `inspect`。在 `docs/ARCHITECTURE.md` 记录组件边界、耦合点、建议落点及证据，标明共享、独有、不存在或待验证。这一步只采证和写文档。 |
| R1–R5 | 先保存 Git 设置和审查面板的可比较基线，再依据 R0 划分入口和职责。R2 只提取有证据支持的共享部件；文件行、增删统计和状态图标是候选，不预设 Git 偏好页也有它们。每步拆分对照基线检查退化。 |
| P0–P1 | 先探索并对齐设置外壳与通用行：左侧导航、页面标题、分组卡片、标签与控件行。优先复用既有 `SettingsForm*`，让 Git、Worktrees、本地环境共用实测一致的结构，保留各页独有控件和行为。 |
| P2 | Git 偏好页复用 P1；依据 R0 的页面边界和 R1 的基线验收，不把仓库操作台、文件树或 diff 当成原版 Git 偏好页的内容。 |
| P3–P4 | Worktrees 页先做 E1，再按实测差异对齐。以现有实现为基础，核对仓库分组、空态、列表、清理设置、删除确认及阻止删除等可达状态。 |
| P5–P6 | 本地环境页先做 E1，再按证据对齐列表与可达表单。新建、编辑、删除和校验要区分真实可用能力、测试数据与服务缺口；不把 Projects 或 Worktrees 当成环境数据源，也不伪造成功结果。 |
| P7 | 本机项目页和项目详情（HARNESS-88；子任务 HARNESS-89–93）先做 E1，再按原版差异对齐生产 `LocalProjectsPage` / `LocalProjectDetailPage`。覆盖空/有数据、搜索无结果、长目录、登记/绑定目录、刷新、失败与详情页启动会话；Projects picker、Recent 和已移除的 `ShellPages.ProjectsPage` 不代替本范围。 |
| P8 | 审查面板先做 E1，再对齐独有的头部、来源、筛选、文件树与 diff。复用 R2 确认为共享的文件行或更小部件；证据不支持共享时，保留审查侧独有实现。 |
| P9 | 对设置外壳、Git、Worktrees、本地环境、本机项目页及审查面板分别做 E2，换维度并排复查，补状态或选择器。不以外壳的一次通过代替各页核验。 |

**项目与环境的关系。** 当前 Harness 的本机 Project 是一个已登记目录及其 Host/owner、root 和会话 membership；选择项目会把真实 root 用作新会话 `cwd`。它不是执行环境配置，也不等同于 Git Worktree。Codex 设置中的 `local-environments` 则是另一项环境列表/创建/选择能力；Harness 目前没有对应的 Environment 实体或 Project–Environment 绑定。HARNESS-88 需要通过原版实测记录项目是否选择、拥有或只使用环境，以及与 Worktree 的实际关系；在取得证据前不假定任何一对一关系，不将已注册目录的创建/绑定误写为环境管理。依据：[Projects 实现契约](projects-local-implementation-contract-2026-10-07.md)、[SET-27/SET-28 差距](../ui-migration-gap-matrix.md)。

**页面探索。** E1 在各区域改动前盘点结构和行为，把可达状态及原版证据记入该区域账本；E2 在有对应 Harness 证据后换维度复查，例如从数据和交互转到键盘焦点、窄窗、主题或动效。每轮记录范围、新发现和未覆盖项；若仍发现新状态，补入账本并复查，直到在声明范围内的一轮没有新发现。探索清单至少含空态、有数据、编辑中、新建／删除对话框和校验错误。实测不适用才标 `N/A`，没测到仍标待验证。

**场景导航与验收。** 每个场景记录初始页面和 fixture，用[现有 schema](replica-components.md#选择器与状态-schema)的 `before` 和实测唯一选择器导航（如点设置，再点 Worktrees），用 `after` 记录恢复动作。编辑、校验等如需现有脚本不支持的动作，使用隔离 fixture 和独立行为采证步骤。各区域沿用账本的原版采集、Compose 证据、离线比较与完整窗口核验四个关卡。

### HARNESS-96 R1：Changes reference entry

R1 的 Git Settings 和 Changes 场景分别使用 [`git-pages.selectors.json`](../../scripts/replica/git-pages.selectors.json) 中的 `settings-git-page` 和 `sidebar-changes-panel`。本节记录 Changes 的现场证据，不把 R0 的随机线程当作 fixture，也不将 Changes 的结果算作 Git Settings 的基线。

创建仅含合成改动的临时本地仓库（只在新路径创建；脚本拒绝覆盖已有路径）：

```sh
FIXTURE="$(sh scripts/replica/prepare-changes-fixture.sh)"
printf 'Synthetic repo: %s\n' "$FIXTURE"
git -C "$FIXTURE" status --short
```

此步骤只准备 Git 数据，不会在桌面应用登记 Project、创建 thread 或发送内容。**安全关卡：** 绑定仓库、创建持久 Project/thread 或发送内容须先获相应授权；未确认前不要在项目选择器选择任何条目。没有已授权且可安全打开的专用合成 thread 时，准备 fixture 后停止原版采集。不得读取或记录私有路径、文件、thread ID，或其他项目/线程的名称、正文和 diff。

**2026-11-23 首次尝试：** 用户授权创建一次性合成 Project/thread 后，Home 的「添加新项目」对话框可见，并输入了合成名称 `Harness R1 Synthetic Changes`。命中测试确认：展开「在此电脑上添加文件夹」的设备菜单时，菜单浮层覆盖了项目源文件夹区域的 `添加` 按钮；按钮中心 `elementFromPoint` 命中的是菜单项「此电脑」。关闭菜单后，按钮可被 CDP 鼠标命中并获得焦点。再次激活 `添加` 后，在所查询的 AX 树中未发现目录选择器面板，CDP 也未观测到应用内变化；用户后来确认原生目录选择器可见，不能据此认定它未出现。该轮取消对话框并删除临时仓库，未选择目录、未创建 Project/thread，也未验证重入。

**后续手动设置与两轮现场核验：** 用户手动选择了 fixture 目录并确认信任，随后创建了专用合成 Project/thread，并进行了仅一次获准发送。发送时界面显示的模型是 `6.1 Terra`；后来只在 UI 选中了 `Hy4`，没有证据显示用 `Hy4` 发出请求或收到回复。重入使用已有合成 thread，无需再次发送。

两轮均从干净的 Home 开始（Changes 面板未打开），视口为 2554 × 1317 CSS px、DPR 1、浅色。live agent 已确认 `before` 的合成 thread 标题选择器和 thread summary trigger 各自唯一；先直接点击 thread 后面板仍未出现，再点文字为「变更」的 summary trigger，打开唯一匹配 `[role="tabpanel"][aria-label="变更"][data-tab-id="diff"]` 的面板。「自动换行」按钮在面板内唯一且可用，是 `default`、`hover`、`focus` 的采集目标。每轮都点击「关闭变更标签页」再返回 Home，并确认面板不存在。`before` 和 `after` 登记了这两组动作，不使用私有 thread 路由。

两次正式采集均为 `complete: true`，recipe hash 相同；视口均为 2554 × 1317 CSS px、DPR 1、浅色，组件根和 PNG 均为 1737 × 1269。跨轮的 `default` PNG 哈希相同、`hover` 哈希不同。`run-1` 的 `focus` 哈希等于本轮 `default`，`run-2` 的 `focus` 哈希则不同。`DOM.focus` 实际取得了 DOM 焦点（`focused: true`），但两轮均为 `focusVisible: false`，不能用这些图比较键盘焦点环。状态图像稳定性仍待验证。

正式 reference 显示的是分支比较空态：基于 `main`，提示选择比较分支，且没有匹配的文件；它不是 fixture 的脏工作区补丁。随后 Compose actual 诊断使用真实、干净的 WorkingTree，不是分支比较空态。最终 hardened rerun 的 actual 位于本机 `/tmp/kmp-harness-changes-publish-verified/actual`，对应定向 JVM 日志为 `/tmp/kmp-harness-changes-publish-verified/jvm.log`，离线 verifier 记录为 `/tmp/kmp-harness-changes-publish-verified/offline-report`。该诊断仍未配对，不是像素 diff；离线 verifier 拒绝 probe，没有生成可比较的差异报告或 pixel ratio。Compose 的这个空态没有原版契约要求的 `autoWrap` 控件，因此不支持 `default`、`hover`、`focus` 三态的配对采集。

reference 对 reference 的重复性记录 `/tmp/kmp-h96-reference-repeat.pm0Ymkyg/report.json` 不是 Compose diff：default 为 0 changed，hover 为 10 / 2,204,253，focus 为 3 / 2,204,253。focus 记录 `focused: true` 但 `focusVisible: false`，视觉焦点态仍无定论。

正式采集使用的命令如下；每次运行必须使用新的输出目录：

```sh
node scripts/replica/extract.mjs component \
  scripts/replica/git-pages.selectors.json sidebar-changes-panel \
  build/replica/HARNESS-96-changes-reference-new
```

该命令走本机 CDP，按 `before` 打开面板，只截取目标组件像素，再按 `after` 关闭面板并返回 Home。两次正式采集均成功完成；各自证据记录保存在本机 `run-1` 和 `run-2` 目录，图片不复制进仓库。不得以合成 DOM 或本地截图替代原版证据。

复跑 Compose 空态诊断时，从项目根运行下列方法级测试。`/tmp` 须位于 APFS；每次为构建和 actual 输出分配新的目录，所用原版记录保持只读（也可选择 `run-2`）。这只导出未配对的 probe，不会产出可离线比较的 actual。

```sh
PROBE_DIR="$(mktemp -d /tmp/kmp-harness-changes-publish-verified.XXXXXXXX)"
HARNESS_GIT_CHANGES_REFERENCE_DIR=/tmp/kmp-harness-h96-review-IgExAIKo/run-1 \
HARNESS_GIT_CHANGES_COMPONENT_DIR="$PROBE_DIR/actual" \
  ./kotlin test -m jvm-app -p jvm --build-dir="$PROBE_DIR/build" \
  --include-test=im.hikaru.harness.desktop.GitChangesPanelInteractionTest.exportEmptyChangesViewportProbeWhenConfigured
```

Git Settings 的 Compose 预检（`/tmp/harness-96-settings-git-page-diagnostic-20261123-v4/`，含 manifest 和 PNG）同为浅色、2554 × 1317 CSS px、DPR 1，但路由边界为 `(1075, 0, 728, 1313)`（x、y、宽、高），并非原版 `main`。原版五项偏好控件的候选标签均未找到；单次操作的分支和提交字段不是偏好项，也未发现强制推送、草稿 PR 或可保存的 PR 指令控件。离线 verifier 同样因 probe 不完整以退出码 2 拒绝（本机日志 `/tmp/harness-96-settings-git-page-verifier-20261123-v4.log`），无配对报告或像素差异比率。最终定向测试日志为 `/tmp/harness-96-settings-git-page-targeted-20261123-clean-v4.log`。复跑预检也须使用新的 APFS 构建和输出目录：

```sh
PROBE_DIR="$(mktemp -d /tmp/kmp-h96-settings-compose.XXXXXXXX)"
HARNESS_GIT_SETTINGS_REPLICA_REFERENCE_DIR=/tmp/kmp-harness-r1-settings-reference-20261123 \
HARNESS_GIT_SETTINGS_REPLICA_DIAGNOSTIC_DIR="$PROBE_DIR/actual" \
  ./kotlin test -m jvm-app -p jvm --build-dir="$PROBE_DIR/build" \
  --include-test=im.hikaru.harness.desktop.GitSettingsRouteInteractionTest.exportSettingsGitReplicaPreflight
```

**R1 证据账本（HARNESS-96）**

| 场景 | 原版组件采集 | 匹配的 Compose 导出 | 离线对照 | 配对完整窗口核验 | 汇总 |
| --- | --- | --- | --- | --- | --- |
| `settings-git-page` | `PASS`：`/tmp/kmp-harness-r1-settings-reference-20261123/` 含 `component.json` 和已核验的 `default`、`hover`、`focus`（浅色、2554 × 1317 CSS px、DPR 1）。 | `BLOCKED`：已完成同视口预检，但路由缺少匹配的偏好控件。`/tmp/kmp-harness-git-r1-captures-20261123/settings/` 的整根 PNG（1440 × 900、600 × 800，各有浅色和深色）仅供审查，没有同尺寸三态证据。 | `BLOCKED`：verifier 以退出码 2 拒绝 probe；无像素比较。 | `PENDING` | `BLOCKED` |
| `sidebar-changes-panel`（分支比较空态） | `PASS`：两轮正式采集均完整，两个进入选择器各自唯一，且两轮均成功恢复 Home。此通过仅指采集完成；状态图像稳定性与视觉焦点态仍待验证。 | `BLOCKED`：已完成未配对的结构诊断，但 Compose 没有匹配的状态或控件。`/tmp/kmp-harness-git-r1-captures-20261123/changes/` 的浅色 1738 × 1269 PNG 是合成工作区改动的单张快照，不是分支比较空态或匹配导出。 | `BLOCKED`：verifier 以退出码 2 拒绝 probe；无像素比较。 | `PENDING` | `BLOCKED` |

定向验证：Git Settings 和 Changes 诊断测试各通过 1/1，Node 回归通过 42/42。这些结果不代表配对验收通过，HARNESS-96 未关闭。Git Settings 的原版图像可能含私有值，证据仅保留在本机，不将截图或私有值加入仓库。

**后续生产对齐（与上表的历史 R1 probe 分开记录）**

- Git Settings 现由 `Settings > Git` 默认进入本地偏好页；仓库操作仍有独立入口，Changes、工具卡、transcript reveal 和旧 changes tab 继续解析到仓库操作页，Worktrees 路由保持独立。branch prefix、review delivery 与 commit instructions 持久化在 Harness home 的 `client-git-preferences.json`；它们目前只保存偏好，不改变 Git 操作或 review 行为。强制推送、草稿 PR、合并策略及 PR instructions 保持禁用。
- 偏好页 repository/store/Compose 聚焦测试通过 9/9；路由回归通过 44 个 desktop 与 12 个 shared 测试（`/tmp/harness-r3-route-tests-20261123-v2.log`）。
- 使用真实 `HarnessApp` 路由、内存 store 和 2554 × 1317、DPR 1 的浅色环境完成三态实际导出；证据在 `/tmp/kmp-harness-harness96-r3.10OvUkEb/actual-final`。原版 manifest/image hashes 已核验，reference 未修改。离线 report-only verifier 返回 `DIFF`（exit 1），报告为 `/tmp/kmp-harness-harness96-r3.10OvUkEb/report-final-verified/report.json`：实际根为 2223 × 1313，对照根为 2210 × 1269；坐标/尺寸差异未通过，裁剪尺寸不同，故像素不可比较、没有 pixel ratio。实际导出了 branch-prefix hover/focus；force push、draft PR、PR instructions 已验证为禁用。这里的 focus 不代表 `focus-visible`。
- 偏好页随后将五项偏好收进同一张带分隔线的卡片，并将提交和 PR 指令拆为独立小节。编辑、保存失败后重试、独立路由回返和三态实际导出均经定向验证（3 个 JVM 用例各通过 1/1）；Node 回归通过 42/42。新证据在 `/tmp/harness-git-geometry.QzM3ky30/verified-actual`，未改变基线或 verifier；`verified-report/report.json` 仍返回 `DIFF`（exit 1；30/66）。五个测量部件的宽高均在容差内；两块指令输入区的绝对 y 差由约 101/158 px 降至 12/20 px，但根尺寸及根内相对坐标仍未通过。此采样无生产桌面标题栏，导航宽度也未与参考配对；三态裁剪尺寸不同，不能作像素比较。
- 原生窗口三态导出：`GitPreferencesReplicaExportTest.exportNativeGitPreferencesStates` 通过生产 `DesktopHarnessWindow` 和真实账户 → Settings → Git 导航，断言 Git 项选中、标题栏 44dp、导航栏 288dp；使用窗口内 Compose `GraphicsLayer` 子树图像，不再截取桌面 Robot 像素。live semantics 读取在 EDT 上执行，截图仅由实测 root 范围裁剪；焦点、hover 与禁用状态均断言，输出证据目录为 0700，并校验图像尺寸和内容。定向 JVM 测试通过 1/1。证据 `/tmp/harness-git-preferences-owned-layer-actual-r2-20261124/`，报告 `/tmp/harness-git-preferences-owned-layer-report-20261124/report.json`，实际 manifest SHA-256 `efeeb22730efc33b0a353f710d36e7928898e2eda6bbb2a576ae46d309166b73`；原版 manifest SHA-256 `652e70609585d60821b12b95ca3e4be546a33023fa64ddb700e058471544f47e`，verifier 未变（SHA-256 `d5740116362bfb29cddc047ccc7ee9de858c07e29bcf83e01d8ee3218cb18edd`）。离线对照仍 `DIFF`（exit 1；36/66）：root `(340,45;2210×1268)` 对参考 `(340,44;2210×1269)`；root 与五个部件的宽高在 1px 容差内。其余 30 项均为 root-relative 位置：五部件 x 均偏右 5px；y 相对参考分别低约 41、43、43、32、24px。三态裁剪图为 2210×1268，参考图为 2210×1269，像素均不可比较；视口规格为 2554×1317、DPR 1。此为生产窗口中的 Compose 子树组件证据，不是 OS 完整窗口截图；report-only 对照不是通过。当前 manifest 未绑定源码或构建 digest，故不主张可复现构建产物的密码学来源。
- 原生对齐复测：仅 Git 偏好页将顶部留白由 73dp 调为 32dp、卡片与指令区的纵向间距由 40dp 调为 48dp；其他表单保持原默认值。加载重试测试先滚动到按钮并等待 repository 完成加载，仍断言编辑在重试成功后才启用；240dp 窄栏前缀宽度为 `240 − 32 − 34 = 174dp`，修正旧断言。定向 UI 通过 3/3，原生三态导出通过 1/1。原 verifier 复验为 `DIFF`（exit 1；45/66，较 36/66 多 9 项）：分支前缀和两块指令区的根内 y 已在容差内，剩余 21 项为五部件统一偏右 5px、force push 和 draft PR 分别偏下约 1.59px 和 2.03px（三态相同）。组件裁剪高仍为 1268px，对照 1269px，三态像素不可比较。实际证据 `/tmp/harness-git-align-native-actual-r1-20261124/`，报告 `/tmp/harness-git-align-native-report-r1-20261124/report.json`；未改原基线或 verifier。
- Changes 工具栏已添加 28dp「自动换行」控件，并由面板持有单一 wrap 状态，在 clean/empty 面板和出现 patch 后共用；R1 probe 只记录该控件存在，不声称 WorkingTree fixture 匹配分支比较基线。新增交互测试覆盖 clean→populated 和不触发 Git 修改的预期，但**测试未执行**：APFS 源码副本已编译 `desktop` 与 `shared` 等生产模块，Amper 随后在测试开始前因 telemetry 连接 `127.0.0.1:1` 失败退出 1，无测试计数（日志 `/tmp/harness-r4-wrap-final/jvm.log`）。因此目前仅能确认生产模块编译；wrap 行为无测试验证。
- 该 Settings 实际导出不是完整窗口验收，不改变上表记录的历史 R1 probe 结果。Changes 分支比较仍未实现或配对；不得用现有 WorkingTree/Index diff 代替原版分支比较空态。HARNESS-96 仍未关闭。

**本地页面退役记录（后续改动；以上 R1/R3/R4/R6 证据为历史记录，不回写）**

- `Settings > Git` 只保留本地偏好。repository-operations 页面及其路由入口已移除；遗留的 `repository-operations` 页面或 Git 下 `changes` workspace tab 在状态恢复时被过滤，运行时注入的退役 pane tab 不渲染，调用 `add()` 也不会重新加入。合法 Git preferences tab 保留；独立 `Worktrees` 页面、Host/path fence、Git backend/controller 与共享 diff/stage 原语保留。
- `Settings > Git` 只保留本地偏好。repository-operations 页面及其路由入口已移除；遗留的 repository-operations 路由或旧 Git `changes` workspace tab 在恢复时被过滤，运行时注入的退役 pane tab 不渲染，`add()` 也不会重新加入。合法 Git preferences tab 保留；独立 `Worktrees` 页面、Host/path fence、Git backend/controller 与共享 diff/stage 原语保留。
- Changes 已作为专用 `PageId.Changes` / `HarnessChangesPage` 接入真实 `HarnessWorkspaceTab` 工作区侧栏标签体系，不再只打开线程内部 `ThreadPanelTab.Changes`。New Tab、transcript reveal 和 summary review 入口会创建或复用并选中工作区 Changes 标签；实际 workspace pane 渲染现有 Git Changes 内容。内容严格绑定当前活动 thread、Host 与 repository；无活动 thread 时显示 unavailable，不泄露其他 thread 的 Git 状态。文件卡仅对可证明位于当前仓库内的绝对路径显示跳转；相对、越界或无法确认的路径不显示入口，调用时再次校验 thread、Host、repository、cwd 与 owner generation。专用集成用例验证真实侧栏标签选择/复用/关闭、文件 reveal 和切换 owner 后旧回调不再读 Git。本改动没有增加基准分支比较语义。
- 已删除 legacy `SettingsGitPage` 与只供其页面的 branch/commit/diff UI 测试；保留 Git preferences、Changes dock、Worktrees、window-tab model、thread summary/activity 与 backend 测试。最新 workspace route/strip/reveal/owner/Worktrees 组 39/39、shared shell/PageId/Changes 组 31/31、Worktrees/file-card/thread-summary 组 28/28 通过；Git preferences autosave 组 15/15 通过。Changes panel 组 6/7；唯一失败为 `GitChangesPanelInteractionTest.toolbarWrapStartsInCleanWorkingTreeAndSharesStateWithThePopulatedDiff` 未找到 `menu:wrap`，同一失败在未改动 checkpoint 上复现，未因此宣称 wrap 测试通过。实际 workspace pane 截图：`/tmp/kmp-legacy-removal.Xb6svF/workspace-changes-actual.png`。
- Git Preferences 已移除「保存」按钮并改为编辑停止 400ms 后自动保存；应用根拥有共享 autosave worker，因此离开设置页不会取消待保存任务。写入期间允许继续编辑，写入失败保留 draft、显示错误并暂停自动重试；显式重试由同一根 worker 执行。最终仓库/页面/存储测试 15/15 覆盖挂起写入、保存期间继续编辑、失败重试、多 root/cancel 与离开页面后持久化。应用关闭时不保证 flush 尚未完成的编辑。原生三态导出通过 1/1，新证据 `/tmp/harness-git-preferences-native-actual-changes-20261124/`；完整截图确认无「保存」和「仓库操作」按钮。以未改原版 reference 与未改 verifier 复跑离线对照，报告 `/tmp/harness-git-autosave-verified.Vfsz7v/report/report.json` 为 `DIFF`（exit 1；54/66）：剩余 12 项均是两块指令字段在三态中的 x/宽度差（actual x=741、w=723；reference x=736、w=728）。实际 crop 为 2210 × 1268、参考 2210 × 1269，像素比较不可用；不把这份 report-only 结果称为视觉通过。历史 R1/R3/R4/R6 证据不回写。

### Changes 未提交有内容基线（2026-11-24，独立于历史分支比较）

本轮使用原版已存在的 synthetic fixture，不重新创建项目、修改 fixture 或发送模型消息。原版切到「未提交」，两文件展开；读取 open Shadow DOM 验证三段 synthetic 内容、无 busy，并以间隔 700ms 的两次相等快照确认稳定。不能以 `innerText` 缺少 patch 文本判定空态。

| 状态 ID / 触发 | 原版证据 | Compose 证据 | 离线比较 | 配对完整窗口核验 | 汇总 / 任务 |
| --- | --- | --- | --- | --- | --- |
| `changes-uncommitted-populated`：已存在的 synthetic thread → Changes → 未提交 → 两文件展开 | `PASS`：`/tmp/kmp-codex-uncommitted-reference.aLeoYj/`；`reference/component.json` 与 default/hover/DOM-focus 图像已核验；另含 workspace strip crop。 | `PENDING`（三态未齐）：当前 source-matched 测试报告 9/9，含两项生产 HarnessApp workspace route；默认态单图 `/tmp/kmp-changes-alignment-20261124/evidence/workspace-strip-and-changes-reviewed.png` 已核验 903 × 1317、SHA-256 `1ad2de52e0ab0ed3b6067084294ffd678036b8aa91d8ca109c46a78fc22503ab`。这是测试构造的生产 route/Compose 子树，不是 OS 完整窗口。 | `PENDING`（尚未通过）：同尺寸 diagnostic 对照 103,073 / 1,189,251 像素不相同（约 8.67%），平均绝对 RGB 差 1.672；不遮罩/不重采样，未运行三态通用 verifier，不作为视觉 PASS。 | `PENDING` | `OPEN` / HARNESS-96、HARNESS-99 |
| `changes-source-menu` / `changes-options-menu`：展开顶层及已提交子菜单 | `PASS`（菜单结构盘点）：新目录 `/tmp/kmp-codex-changes-menus-verified.yAwLZb/`；已提交 hover 子菜单为「分支上暂无提交记录」。`supplement-committed-submenu.json` 两次 DOM 稳定，双图哈希相同且已目视确认。不计菜单命令执行验收。 | `PENDING` | `PENDING` | `PENDING` | `OPEN` / HARNESS-96、HARNESS-99 |
| `changes-jump-menu` / `changes-file-actions`：展开跳转、过滤、README 与 untracked 菜单 | `PASS`（菜单/过滤结构盘点）：新目录 `/tmp/kmp-codex-changes-menus-verified.yAwLZb/`；README 过滤只匹配 README，untracked 过滤只匹配 untracked，无匹配显示「没有匹配的文件」，清空恢复两项。README 文件菜单三项；untracked 在分隔线后多红色「删除文件」。各双次 DOM 稳定；PNG 光标/caret 变化故不要求哈希相同，截图逐一核对。不计菜单项执行验收。 | `PENDING` | `PENDING` | `PENDING` | `OPEN` / HARNESS-96、HARNESS-99 |
| `changes-layout-restoration`：探索可逆显示控件后恢复初始布局与焦点 | `PASS`：`supplement-restored-final.json` 核验初始自动布局、未提交 +2 -0、wrap off、文件树可见、两文件展开、无 busy/菜单；最终焦点为 BODY，键盘 `focus-visible` 未验证。 | `PENDING` | `PENDING` | `PENDING` | `OPEN` / HARNESS-96 |
| `changes-keyboard-focus-visible`：键盘进入工具栏控件 | `PENDING`：当前 DOM-focus 采集 `focused=true`、`focusVisible=false`，不构成键盘焦点验收。 | `PENDING` | `PENDING` | `PENDING` | `OPEN` / HARNESS-96 |

- 新 reference 为浅色、2554 × 1317 CSS px、DPR 1。panel root 为 `(1651.796875,46;902.203125×1271)`，三态 PNG 为 902 × 1271；包含 workspace strip 的独立 crop 为 `(1650.796875,0;903.203125×1317)`，PNG 为 903 × 1317。两种 crop 不混作同一比较输入。
- 原版 manifest SHA-256：`e5f03149de6bc57f5afada1e897d055822b9302288df604155c113008ee9b57a`；workspace PNG SHA-256：`e13a5e6fcf1a457db2270725b42caac0583d64bbb0809131bf9b3466bc7ae13a`。本机证据不加入仓库或外部报告。
- 菜单探索只打开菜单及可逆显示控件；不执行删除、提交、暂存、丢弃、复制 git apply 命令或编辑器导航。旧目录曾出现跨菜单命名/图像观察不一致，原因未确证；以后以新目录的稳定索引为准。新证据已证实「删除文件」仅出现在本次 untracked 文件菜单；不将它泛化为 README 菜单项，也不因已见菜单就擅自增加破坏性操作。Jump 两次 DOM 相等、图像均对应跳转列表，但输入光标闪烁使 PNG 哈希不同，不计像素稳定通过。
- 此 populated working-tree 基线不替代历史分支比较空态，不关闭其语义/配对缺口。旧 wrap 测试失败、Settings 的 12 项位置/宽度差及 1px crop 高差也不因此消失。

**原版可见控件盘点（不是 Harness 已实现清单）**

| 入口 | 已观测原版内容 / 状态 | 验证边界 |
| --- | --- | --- |
| 来源 | 上一轮、未提交（选中）、未暂存、已暂存、已提交（子菜单箭头）、分支；本次 fixture 的已提交子菜单为「分支上暂无提交记录」 | 顶层和空提交子菜单均已展开核验；未验证有提交列表时的状态或各来源的 diff 语义一致性。 |
| “变更”选项 | 加载完整文件（选中）、渲染预览（未选中）、词级差异（选中）、隐藏空白字符（未选中）、隐藏导入内容（未选中）、复制 git apply 命令 | 已核验菜单图像；没有执行复制命令，不能把显示菜单项当作功能通过。 |
| 跳转到文件 | 搜索框；README.txt、untracked.txt；README 选中 | 已核验按 README/untracked 过滤、无匹配空态、清空恢复两项；键盘焦点仍未验收。 |
| README 文件更多操作 | 复制路径、在编辑器中打开、折叠文件 | 无「删除文件」；没有执行复制或编辑器导航。 |
| untracked 文件更多操作 | 复制路径、在编辑器中打开、折叠文件；分隔线；红色删除文件 | 不执行删除，也不把此差异泛化到已跟踪文件。 |
| 工具栏直接按钮 | 刷新、自动换行、折叠全部差异、差异布局、隐藏文件 | 当前恢复状态为 wrap off、自动布局、文件树可见、两文件展开。可逆显示探索不等于 Harness 同状态验收。 |

**本轮实现审查与回归（功能快照通过，视觉未验收）**：此前发现的非 workspace 高度/scope 泄漏、选中态复位与重复点击不 reveal、workspace 搜索无入口以及空文档丢失 toolbar 均已修复。独立 reviewer 对三个产品/测试文件 diff SHA-256 `281b65a42c610ba1e1d7762d6f3b379033a192f68b0de5cc105a65b77a554c03` 完成复核；修复路径未见新的具体缺陷。APFS 日志 `/tmp/kmp-changes-alignment-20261124/final-reviewed-tests.log` 与 JUnit XML 核验 9 个方法、0 failures/errors/skips：7 个 panel 方法和 2 个实际 HarnessApp workspace route 测试。其中两个 opt-in 导出方法因未设置其环境变量提前返回，所以实际执行 7 个行为场景；不把 JUnit 的 9 个通过方法概括为 9 个有效行为场景。后两项覆盖 populated 选择/重复展开、搜索开关、文件过滤/可见及 ready 空文档下控件保持。此轮不声称已完整测试所有 native 路由或原版菜单语义。

同尺寸诊断产物为 `/tmp/kmp-changes-alignment-20261124/evidence/comparison/` 的 `comparison.json`、`side-by-side.png` 和 `absolute-difference.png`；首次不匹配 103,073 / 1,189,251（MAE 1.67204）。第一窄轮改文件头 glyph/inset、文件区间距和 workspace stage 按钮至非交互状态标记；新证据 `/tmp/kmp-changes-alignment-20261124/evidence/comparison-narrow2/` 显示 103,034 mismatches（MAE 1.66283），略有改善但仍未视觉通过。可见残差含 toolbar 次序/图标、文件头操作缺失、diff 行纵向位置、颜色/gutter 细节。大面积白色使全图统计稀释控件区域误差，百分比和 MAE 不是视觉相似度或接受阈值。第二窄轮根据原版同尺寸图像的像素测量调整 diff 行/gutter 几何与 added-line 色（`layout.json` 无该行几何，故不把像素测量写成 DOM spec）。`rows3-final-tests.log` 与 XML 核验 9 个方法通过，其中 7 个行为场景；三文件 diff SHA-256 `fc252af82d4b389a5eb8dd8e23b907f8ff656e92a0c12cffa25eb4ad1bc27b97`，`git diff --check` 干净。新图 `/tmp/kmp-changes-alignment-20261124/evidence/workspace-strip-and-changes-rows3-final.png` 为 903 × 1317，SHA-256 `630f1900482d7ca930054583bb956ac68468eb58097b85c538661b3f573b9688`；`comparison-rows3-final/` 记录 mismatch 76,026 / 1,189,251（约 6.39%），MAE 1.45692，较前轮改善但仍非视觉 PASS。该行渲染改动已获独立只读复审：指定三文件 hash 一致，未发现新的具体 correctness 缺陷；首文件 spacer 为通用 index 规则，未匹配 fixture 文件名/内容。仅源码复核不代表多字体/缩放实机验证。toolbar/file actions/侧栏树残差与三态/native/键盘焦点验收仍待补。下一窄轮只按真实 handler 映射对齐来源 chip 与已有工具栏控件；保留可达内容搜索，不把它伪装为 jump，不画无 handler 的 layout/file 操作。各轮另用新证据与测试，不覆盖历史结果。

**来源/工具栏窄轮（toolbar5）**：workspace 来源 trigger 改为内容自适应 label + chevron；现有 handlers 依次承接 compact options、独立差异搜索（相对原版额外控件）、jump/reveal、refresh、wrap、collapse、layout、文件栏显隐。原版 options 六项在 compact 菜单盘点齐全，但 `加载完整文件` 与 `隐藏空白字符` 缺 workspace 实现回调，故禁用；不能据显示齐全声称功能对齐。preview、word diff、hide imports 与命令复制沿用已有实际逻辑，未新增 Git 后端语义。`toolbar5-tests.log` + XML 已核验 9 方法通过（7 实际行为场景）；扩展 route 验证 preview 内容、word span 样式、import 行隐藏、synthetic gitApply 命令复制反馈、jump/reveal、选中/搜索/空文档控件。三文件 diff SHA-256 `7ddc38f0348804f64705500882e995f799126ec4ae42d2404ee363e28ba22558`，格式检查干净，独立只读 reviewer 在相同三文件 hash 上未发现具体 correctness 缺陷；测试由实现代理执行、协调方核验日志/XML，reviewer 未重跑。新默认图 `/tmp/kmp-changes-alignment-20261124/evidence/workspace-strip-and-changes-toolbar5.png` 为 903 × 1317，SHA-256 `ecd9eeb5f692723e32aa604e3d8b97dd40c9ab4c88becb1f0b8d117a6ddaaa11`；`comparison-toolbar5/` 的无遮罩/不重采样诊断 mismatch 75,952 / 1,189,251，MAE 1.427334，仍非视觉通过。原版额外缺失功能、图标/间距、file-header 操作、三态、完整 native 窗口与键盘焦点等验收仍 OPEN；此前历史 wrap 失败已由当前定向方法复测通过，不抹除失败记录。

**原生完整窗口运行关卡（2026-11-25，populated 状态 BLOCKED）**：隔离的生产 `DesktopHarnessWindow` 从临时 APFS source 启动，使用新 home、dummy-only credentials、synthetic local provider（无效本机 endpoint），并通过真实 UI 注册临时 synthetic project、进入 workspace Changes；未发送用户消息、未调用模型、不注入 UI state。实际窗口显示「无法加载更改 / 当前没有可用的会话工作目录」，因为公开 UI 未提供无需发送即可建立空会话/cwd 的入口，故 populated native interaction、native 空态 controls、hover/default/keyboard focus-visible 配对均为 `BLOCKED`。有效完整窗口截图 `/tmp/kmp-changes-native.COn9jk/evidence/native-window-9055.png`（CoreGraphics 唯一 onscreen window 9055，1800×1000；SHA-256 `b6e1e05520962bd5f1004a1c9f9f0211e13ed4f5719d9abdb2a3cbf0b6d121c2`）已打开核对；MCP 两次 wallpaper 截图在 manifest 中标记无效，不作证据。运行命令、隔离输入、UI 动作/错误、model send count 0、截图索引见 `/tmp/kmp-changes-native.COn9jk/evidence/evidence-manifest.json`、`native-actions.json` 和 `native-semantic-snapshots.json`。MCP buildContinuous=false，未 reload。原 `session.pid` 按字节 compare-and-restore 成功；只停止经 JVM argfile 确认的隔离 PID 83571，未 signal 其他进程。Native 失败不推翻 production composition 9-method/JUnit 结果；后者也不替代此 native gate。

**工具栏候选（toolbar6，未采用）**：仅在 APFS 镜像试验文件跳转、折叠与拆分布局图标，以及三处 6dp 间距。`toolbar6-tests.log` 记录 9 个方法成功；浅色默认图的全图像素差由 toolbar5 的 75,952 增至 76,028，固定工具栏区域的平均绝对 RGB 差也由 9.2893 增至 9.5428，不能宣称视觉改善。独立复审发现 Canvas 混用裸像素坐标与 dp 描边，2× 下图标会偏小且偏位；拆分图标又以白色绘制分隔线，深色下会露出白线。额外 18dp 间距未验证窄栏可达。候选未写入工作树；修正后需验证缩放、深色、窄栏及统一／拆分往返，再用同一区域对照决定采用范围。

**工具栏修正版（toolbar8，已应用，未验收）**：工作区文件跳转与拆分布局图标采用同一 14 单位视口缩放几何和描边，拆分斜线留空透出主题底色；折叠保留原图标，刷新／换行／折叠之后的总间距为 6dp。独立复审无阻塞项，已将候选精确应用于工作树；两个生产文件和一个测试文件均与已测试 APFS 版本逐字节一致，三文件 `git diff` SHA-256 `7312e07be31e9924874bc986be2bd1d8d8a26953a1184330f338b2b23d86033a`，`git diff --check` 干净。`/tmp/kmp-changes-alignment-20261124/toolbar8-tests-final2.log`：10 个方法通过、0 失败（其中两个 opt-in 导出方法提前返回）；新增 400dp 深色 2× Skiko 路由用例验证工具栏可达并实际点击统一 → 拆分 → 统一。360dp 初探未找到文件栏按钮语义，不作可达结论。证据清单 `/tmp/kmp-changes-alignment-20261124/evidence/toolbar8-corrected-manifest.json`。与同一原版 903 × 1317 crop 比较，固定工具栏区域 `x=[640,903), y=[48,91)` 的 RGB MAE 从 9.289327 降至 8.209037；扩展区域 `x=[620,903)`、同一 y 范围从 8.632838 降至 7.897198。不遮罩、不缩放；全图 75,934 / 1,189,251 像素不相同，拆分图标局部仍有退步。这不是整体视觉、键盘焦点或有内容的原生窗口通过结论。

**后续视觉微调（基于本地提交 `8f7bbc19`，未提交）**：仅改 `GitChangesPanel.kt`、`GitPageComponents.kt`；来源 chip 内部文字／chevron／计数下移 1dp、调整计数间距，不移动点击框；缩小并对齐已有 workspace 工具栏 glyph，compact wrap 仅用于 workspace，旧页面保留默认图形。未增加菜单项或操作、未移除独立差异内容搜索；折叠自绘方案未采用，保留 ChevronDown。当前两文件 diff SHA-256 `e0cfa6b1b0066dc3296b0f9454a4df33e44e756ce52b6de2c25f07ffa03a6a91`；生产文件 SHA-256 分别为 `828b55966c691bb593249dea4ddce6b10b6bd6fc6ecc3a10b160ddaceb208cfa`、`d05b4f542740f8c14e0d071f545af34e1705fc366680b08a342b9929b944add6`。测试文件未改。

本次最终测试直接使用 checkout `/Volumes/Data/IdeaProjects/kmp-harness` 为 `--project-dir`，仅 `--build-dir=/tmp/kmp-changes-alignment-20261124/build` 位于 APFS；已核验原始调用，旧 `/tmp/kmp-changes-alignment-20261124/source` 镜像未参与本次测试，不能声称与它逐字节一致。日志 `toolbar-final-1795570366-tests.log` 记录 10 个方法通过、0 失败，其中 8 个实际行为场景、2 个 opt-in 导出方法提前返回；覆盖已有 workspace 路由与 400dp 深色 2× 控件可达、统一／拆分往返，但不是原生 OS 窗口或完整深色配色验收。浅色图 `workspace-strip-and-changes-final-1795570366.png` 为 903 × 1317，SHA-256 `dedc734da44e9fc3b600b22e903fe1e3ecc979dce4ff10f77e5e22bf0b9f53ad`；深色图 `toolbar-final-1795570366-dark-narrow-2x.png` 为 800 × 1592，SHA-256 `74893a0bc8aa373b0d4e54d8bf3c77b9ce675143b4de9557974f650406273758`，均在本机 evidence 目录。

与 toolbar8 使用同一原版、同一固定 ROI，不遮罩、不缩放。下表同时列 RGB MAE 和不相同像素数，避免只选有利指标；两者均不是相似度或通过阈值。

| 区域 | toolbar8 MAE → 本轮 MAE | 不相同像素数：前 → 后 |
| --- | --- | --- |
| 固定工具栏 `x=[640,903), y=[48,91)` | 8.209037 → 7.280367 | 5,715 → 5,721 |
| 扩展工具栏 `x=[620,903)`，同 y | 7.897198 → 6.785575 | 5,753 → 5,725 |
| 来源 chip | 13.999552 → 8.670831 | 2,571 → 2,453 |
| 选项 | 4.018707 → 2.476616 | 91 → 141 |
| 跳转 | 9.867347 → 7.125000 | 145 → 127 |
| 刷新 | 9.106293 → 6.036139 | 112 → 95 |
| 换行 | 12.643282 → 9.382653 | 130 → 128 |
| 折叠 | 6.030612 → 6.273810（退步） | 78 → 81 |
| 布局 | 14.657738 → 8.088010 | 324 → 281 |
| 文件栏按钮 | 22.568034 → 22.568034（未改） | 1,023 → 1,023 |

细分 ROI 坐标及原始结果见本机 `evidence/toolbar-final-1795570366-roi.json`；`evidence/compare-final-1795570366/comparison.json` 记录全图 MAE 1.419807 → 1.385119、75,934 → 75,788 / 1,189,251 像素不相同。大面积空白仍会稀释误差。总体分类保持 `diagnostic-not-visual-pass`；折叠和文件按钮残差、文件头操作缺失、hover／键盘 focus-visible、360dp 和 populated 原生窗口验收均未关闭。独立源码复审核对上述源码和 diff 哈希一致，并发现 workspace 胶囊的 `.border(...).offset(...)` 顺序使边框停在原位、内部控件及点击范围位移，首控件可能超出边框。该问题已进入最小修正与包含关系回归，修正前证据不能作为最终候选；本轮不提交、不推送。

**胶囊边框修正（capsule-1795571359，已复审，未提交）**：将 workspace 胶囊 modifier 顺序改为 `height → offset → testTag → border → padding`，让边框与控件一起平移，不改变已测控件位置。400dp 深色 2× 用例新增六按钮 semantics bounds 四边均位于胶囊 bounds 内的严格断言，并保留统一 → 拆分 → 统一实际点击。独立只读复审确认原 finding 已修复、该增量未发现新具体缺陷；包含断言不等于圆角区域或指针分发验证。协调方复核当前源码 hash 与 reviewer 一致：`GitChangesPanel.kt` 仍为 `828b55966c691bb593249dea4ddce6b10b6bd6fc6ecc3a10b160ddaceb208cfa`，`GitPageComponents.kt` 为 `dbaab39926424d61a85585c0a0488747a59b611d6c0cd4e08aafd50978cbca44`，测试文件为 `97484f7fefc3424950cc4bb2f3d72e1b959f0fa8e5d1b963d6cd36611959c49c`；两生产文件 diff SHA-256 `8de273f9f3b6fddb998c9cacf5ce9758b9b46cda839da431853a6417b0717289`。

最终日志 `/tmp/kmp-changes-alignment-20261124/toolbar-capsule-1795571359-tests.log`：10 方法成功、0 失败，8 个实际行为场景、2 个可选导出提前返回。实际 checkout 为 project-dir，APFS 临时 build-dir，非源码镜像测试。浅色 `evidence/workspace-strip-and-changes-capsule-1795571359.png`（903 × 1317）SHA-256 `7c9393a555ab72957e6f34f03dacc5c5867a85fef332303331740d8b24dcccc2`；深色 `evidence/toolbar-capsule-1795571359-dark-narrow-2x.png` SHA-256 `38ae49065490e1f8b14063d438813eec167bac7d77b3d49ee8662b4e049f9741`。图像均为 Skiko composition capture，不冒称原生窗口。

同原版固定 ROI 的全部本轮结果见 `evidence/toolbar-capsule-1795571359-roi.json`：相对上一轮 final，工具栏 MAE 7.280367 → 6.433784（不相同像素 5,721 → 5,536），扩展区域 6.785575 → 5.998822（5,725 → 5,540），选项 2.476616 → 2.030187（141 → 95）；布局 8.088010 → 8.332058（281 → 284，边框移入，退步）。来源 8.670831、跳转 7.125000、刷新 6.036139、换行 9.382653、折叠 6.273810、文件按钮 22.568034 及这些区域的不相同像素数均不变。相对已提交 toolbar8，固定工具栏 MAE 8.209037 → 6.433784、像素数 5,715 → 5,536；折叠仍略退步、文件按钮仍未改善。`evidence/compare-capsule-1795571359/comparison.json` 记录全图 75,603 / 1,189,251 像素不相同、MAE 1.377068，无遮罩或缩放，分类仍为 `diagnostic-not-visual-pass`。保留本轮修正，但不关闭既有视觉、完整深色配色、hover／focus-visible、360dp 或 populated 原生窗口缺口；未提交、未推送。

**下拉菜单视觉对齐（2026-11-25，基于 `db8d0f14`，进行中）**：本轮优先现有来源、选项、跳转文件菜单的表面、圆角、内边距、条目高度、文字／图标与选中态；以本机缓存原版菜单的实际内容及截图配对为依据，不凭历史文件名认定菜单状态。保留能力限制、回调与键盘语义；不新增无 handler 的文件操作，不因视觉对齐启用既有禁用功能。优先 workspace 局部样式，避免影响其他页面的公共 popup 默认值。不得把已观测原版菜单清单视作 Harness 菜单通过；新候选仍需真实生产 route 的菜单打开／过滤／关闭回归及无遮罩、无重采样诊断证据，键盘 focus-visible 和原生完整窗口缺口另计。本轮不操作原版 CDP、不发送模型消息、不执行破坏性 Git 操作，未经新授权不提交或推送。

当前 Harness 菜单通过真实 `HarnessApp` 的 `GitRouteFixture` 打开并从弹出层节点采集：默认面板截图不能替代菜单图。收紧行高前 source、options、jump 分别为 320 × 80、320 × 224、320 × 80；workspace 条目设为 28.5dp 后，来源宽 202dp、跳转宽 360dp，options 保持既有宽度。选项行高参考已核验菜单的共同几何，不作一一配对；仍禁用没有真实动作的选项。此前来源仅保留两个本地入口；workspace Changes 后续已补入真实基准分支子菜单，但仍不虚构云端、last-turn、commit 与 PR 来源。`/tmp/kmp-jump-focus-review-final-20261126/` 的三张实际弹出层图分别为 `source-menu.png`（202 × 66）、`options-menu.png`（320 × 182）、`jump-menu.png`（360 × 94）。这些尺寸只验证当前实现，不代表原版菜单项或原生窗口已对齐。

跳转弹窗补齐原版已观测的搜索栏，按路径忽略大小写过滤，保留无匹配提示、清空恢复与选择后 reveal；搜索状态独立于右侧文件树过滤。中间阶段仅有列表的跳转图为 360 × 66；加入搜索后为 360 × 94，接近历史原版 DOM 记录的 360 × 93.6875。`/tmp/kmp-changes-menu-search-20261126-final/` 有当前 source（202 × 66）、options（320 × 182）、jump（360 × 94）；截图均是合成路由的弹出层，不是原生窗口。原版临时 PNG/JSON 在本轮复核时已不在原路径，历史几何仅作为已记录参考；不同菜单项、背景与焦点态也不适合直接作逐像素配对，不给 MAE 或视觉 PASS。此处保留中间阶段记录；最终键盘验证与截图见下文。

**跳转搜索键盘回归（`kmp-jump-final-20261126`）**：搜索栏补入装饰性放大镜，打开和重开时输入框获焦；重开时才清空查询，不在待分发选择的关闭过程中重置列表。当前 checkout 以仓库 Kotlin 运行器和 APFS 构建目录执行 `populatedWorkspaceChangesUsesContinuousDiffAndRightFileLane`，`/tmp/kmp-jump-final-20261126/route-test.log` 核验 1 个方法通过，含 README 过滤、无匹配、清空恢复、单结果 Down → Enter 跳转、Esc 关闭、重开无残留、鼠标跳转及独立文件树过滤。最新 jump 图为 360 × 94，SHA-256 `96962485e3a823cc38c53b99f5e7ff7469dd5fb3b173ad714af890a26b8047b2`，无重采样或遮罩；此测试验证实际焦点与按键操作，不是原生 focus-visible 视觉验收。另将 `queuedMenuSelectionRejectsChangedOwner` 单独运行于干净 `db8d0f14` 源码归档及当前 checkout，两者均因相同未附着的 Compose Modifier 读取 CompositionLocal 而失败；本机日志分别为 `/tmp/kmp-jump-verify.aa6ipx/baseline-owner.log` 和 `/tmp/kmp-jump-final-20261126/current-owner.log`。不是本轮新增失败，不代表整个共享测试类通过。独立复审发现旧候选按方向键只更新活动项，不会把真实焦点由搜索框移到菜单项；上述 Down → Enter 能完成跳转，不等于行焦点转移已验证。旧候选由下述焦点修正替代。未提交。

**方向键焦点修正**：workspace 跳转弹窗仍由搜索栏获得初始焦点；按 ↑/↓ 后让活动菜单项真正获得焦点，包括只剩一项、活动项未变化的情况。测试新增两项时 ↓/↑ 来回切换、点击回到搜索框、单项时 ↓ 后检查行焦点及 Enter 跳转，并保留 Esc、重开清空检查。最新 workspace 路由测试和通用菜单键盘测试各通过 1 个方法，日志分别在 `/tmp/kmp-jump-focus-review-final-20261126/route-test.log` 与 `/tmp/kmp-jump-focus-review-20261126/menu-keyboard.log`。修正后的 360 × 94 默认打开态 PNG SHA-256 与前版一致，方向键后的焦点变化由交互断言验证；不声称原生焦点外观验收。四个源码与测试文件 diff SHA-256 `4b65c9627b5e066ddb62e8babe1aa6604e6f3a8b11cd22fd3f2931ff63b465cc`。独立复审核对了上述方向键断言，也发现两个未被该版本测试覆盖的问题：用户点回搜索框后，筛掉活动项会把焦点抢回结果行；搜索框获焦时，菜单抢先处理空格与 Home/End。以下为文本编辑与菜单导航分工的后续修正；未提交。

**搜索编辑与菜单导航分工**：仅 workspace 跳转弹窗报告搜索框的实时焦点。输入框获焦时将空格、Home/End 交给文本编辑；筛选结果变化只更新活动项，不主动把焦点移出搜索框。方向键仍可把焦点移到结果，Enter 跳转、Esc 关闭；其他菜单保留原键盘行为。独立代码复审未发现新的产品代码问题。用当前 checkout 和独立 APFS 构建目录运行，workspace 路由与通用菜单键盘用例各通过 1 项：`/tmp/kmp-jump-final-route-verified.WGEWMG/route.log` 与 `/tmp/kmp-jump-menu-keys.sg8hac/menu.log`；通用菜单运行后只修改了 `jvm-app` 路由测试断言，未改 `ui-foundation` 源码或测试。路由断言覆盖筛选后搜索框保持焦点、Home/End 之后的插入位置、方向键转移焦点及 Enter、Esc、重开。测试分别验证注入 Spacebar 不触发选中关窗，以及输入空格后文本值正确；Compose Desktop 的按键注入器不为 Spacebar 生成字符，因此不把两项合起来等同于原生物理按键输入验证。仅完成定向验证；没有做全套测试或原生视觉验收。未提交。

**单文件菜单候选（2026-11-27）**：历史采证记录 README 与 untracked 菜单均有「复制路径」「在编辑器中打开」「折叠文件」；untracked 菜单另有红色「删除文件」。workspace Changes 实现推断的溢出触发器，以及「复制路径」（复制展示的仓库相对路径）和「折叠文件」；不暴露未实现的编辑器打开或删除操作，legacy 路径不变。212 dp 菜单宽度与 28.5 dp 行高是候选值，不是完整原版视觉匹配证据；原始截图已从临时目录清理，触发方式未经确认。原始 NTFS checkout 上 Amper 在读取 `modules/llm-retry/resources` 属性时以 `Invalid argument` 退出；改用 commit `bc61f103` 的隔离 APFS 源快照与 `/tmp` 构建目录运行定向生产路由测试，通过 1/1（0 失败）。快照中的 `GitPageComponents.kt` 与路由测试文件经 SHA-256 核对与提交 blob 相同；日志 `/tmp/kmp-harness-bc61f103-focused-test.log`，源码快照 `/tmp/kmp-harness-bc61f103-snapshot`，构建目录 `/tmp/kmp-harness-build-bc61f103`。这是隔离源码快照上的定向验证，不是原始 NTFS checkout 构建，也不是全套测试或原生视觉验收。原版来源菜单缺失项仍因现有来源模型不支持而不造假。

**workspace Changes 选项菜单能力接通（2026-11-27）**：将已支持的「加载完整文件」与「隐藏空白字符」由禁用候选改为实际操作；两者更新独立的 `reviewDiffRequest` 并仅重读 review diff，保留当前 WorkingTree/Index 来源，不改 Settings → Git 的 `diffRequest`。生产路由测试同时验证菜单项可用、两种选项对两个来源都发出正确请求，并覆盖既有预览与词级差异切换。测试在 APFS `git archive` 源快照上通过 1/1（0 失败），六个修改的 Kotlin 文件与当前候选逐字节核验；日志 `/tmp/kmp-harness-review-options-test.log`，快照 `/tmp/kmp-harness-review-options-apfs`，构建目录 `/tmp/kmp-harness-review-options-build`。`git diff --check` 通过；未跑全套测试或原生视觉验收，尚未提交。

**workspace Changes 基准分支来源（2026-11-27）**：来源菜单接入真实 Git 分支清单，子菜单选择完整 ref，以 `GitDiffSource.BaseBranch` 更新独立 `reviewDiffRequest` 并显示已选分支名；保留完整文件／忽略空白选项，分支比较不展示暂存操作。无分支时显示禁用的「没有可比较分支」，加载与失败态同样不伪造可选 ref；线程旧来源入口与 Settings → Git `diffRequest` 保持独立。生产路由测试验证真实分支 ref、label、选项保留及空分支不可选，3/3 通过（0 失败）。在 `/tmp/kmp-harness-branch-source-apfs`（`git archive HEAD` 加当前候选覆盖）运行 `./kotlin test -m jvm-app -p jvm --build-dir=/tmp/kmp-harness-branch-source-build --include-test=im.hikaru.harness.desktop.GitSettingsRouteInteractionTest.workspaceReviewCanCompareAgainstAnExistingBranch --include-test=im.hikaru.harness.desktop.GitSettingsRouteInteractionTest.workspaceReviewDoesNotOfferABaseBranchWhenNoBranchesExist --include-test=im.hikaru.harness.desktop.GitSettingsRouteInteractionTest.workspaceReviewOptionsRefreshOnlyTheSelectedReviewSource`；最终回归先在 `/tmp/kmp-harness-branch-menu-navigation-final.xYrFa0Nq` 通过 3 项，覆盖「返回来源」立即打开主菜单、Esc 关闭后重开主菜单及随后选分支；未单独测试点外关闭。后续复核发现会话侧栏 Changes 复用 review source 时可能清除工作区分支；已在 `GitState` 拆分 workspace review 请求与线程 review 请求，分别保留基准 ref、diff 选项和读取作用域，仍由同一 controller 的 repo/binding reset 与 read fence 管理。新增隔离回归并重跑现有线程 Changes route；最终 `/tmp/kmp-harness-thread-isolation-final.sB0tPzBR` 5 项通过、0 失败。原版来源菜单分支行的 hover 行为没有直接采集；为对齐已观测到的顶层来源与已提交子菜单采用保守推断，分支行 hover 打开相邻子菜单，点击和键盘激活仍可用。新增生产路由测试覆盖 hover 时主菜单保留、Esc 关闭并重开、键盘激活及选中完整 ref；这属于 Harness 交互验证，不是原版 hover 的直接实测证据，比较语义和原生视觉仍未验收。最终冻结候选在逐字节匹配的 APFS 快照 `/tmp/kmp-harness-branch-hover-final-20261128T072654Z` 上完成定向生产路由测试 7/7（0 失败、0 中止），日志 `/tmp/kmp-harness-branch-hover-final-20261128T072654Z.log`，构建目录 `/tmp/kmp-harness-branch-hover-build-20261128T072654Z`；覆盖 hover 展开/父菜单保留、Esc、键盘打开、完整 ref 选择及六项既有分支/选项/隔离回归。`git diff --check` 通过。该 hover 交互是依据原版已观测子菜单模式作的推断，不是原版同态交互采证；未跑全套测试或原生视觉验收，当前修改未提交。

**workspace Changes 基准分支子菜单复核与修正（2026-12-05）**：
- **原版证据核查**：本机未安装原版 Codex 桌面端且无活跃 CDP（9222/9223/9229），实时 CDP 采证仍为 `BLOCKED`。静态核查仓库归档的 `references/codex-26.1027.61615-24141/full-restore/02-baseline/formatted/webview/assets/review-header-source-controls-45c786e8b02e.js` 与 `app-shared-601019a330d7.js`（`FlyoutSubmenuItem` = `kxn`）：原版 `review-header-source-controls` 中 `branch` 项在选中后于 review header 独立渲染 `{currentBranch} → {targetBranch}` 分支选择器，而来源菜单内嵌级联子菜单（如 `Commits` / `Pull requests`）统一采用 `FlyoutSubmenuItem`（Radix `DropdownMenuSub`）：宽屏 hover 展开（延时 `Nxn = 200ms`）且父菜单保持可见、触发行在 `data-[state=open]` 高亮、hover 同级项时关闭子菜单、点击触发行保持展开、`ArrowRight`/`Enter`/`Space` 打开并进入子菜单、`ArrowLeft` 仅关闭子菜单回父行、`Escape` 关闭整组菜单、长分支名采用单行截断。此为静态归档源码分析，不替代实时原版 CDP 交互与同态视觉采证。
- **问题定位与修正**：
  1. `HarnessOverlays.kt` 原候选在 `LaunchedEffect(expanded, model)` 无条件重置 `activeKey`，导致既有回归 `HarnessComponentInteractionTest.menuRealKeyboardNavigatesSkipsAndActivatesOrDismisses` 失败；改为拆分弹窗内 `hoveredKey`，重开时始终清 `submenuKey`/`hoveredKey`，通过 `HarnessMenuModel.topLevelSelectable` 仅保留顶层叶子项 `activeKey`，子菜单父项或子项一律回落到首项。
  2. `HarnessOverlays.kt` 此前仅在 `onItemHover != null || entry.children.isNotEmpty()` 时挂 hover 监听，导致无 `onItemHover` 时移回「未提交」「暂存区」无法关闭「分支」子菜单；改为按 `hasSubmenus` 为全部同级行挂载 hover 监听，悬停同级行或禁用行时立即关闭子菜单；点击「分支」行保持子菜单展开，触发行在 `submenuKey == key` 时保持高亮。
  3. 键盘 `Enter`/`Space`/`DirectionRight` 打开子菜单后将 `activeKey` 同步至首个可交互子项，并向 `HarnessMenuCard` 传入 `activeId`、`onHoverItem` 与 `requestInitialFocus = false`（修复非聚焦子弹窗尝试抢焦点及键盘移动无高亮问题），`DirectionLeft` 仅关子菜单回父行，`Escape` 同步关闭父子菜单；`HarnessContextMenu.kt` 补齐选中项 `✓` 标记，紧凑子菜单收紧边距并设置 `maxLines = 1` 单行省略截断。
  4. `GitChangesPanel.kt` 收紧 workspace `readyDiff` 匹配条件为同时核对 `source` 与 `baseRef`，防止切换分支或切回 `WorkingTree`/`Index` 时泄漏旧分支快照；`BaseBranch` 处于 `Loading`/`Failed` 时显式呈现对应状态，不回退显示工作区 `statusContent`。
- **定向验证（本机 APFS checkout）**：
  - `ui-foundation`（`HarnessComponentInteractionTest.menuRealKeyboardNavigatesSkipsAndActivatesOrDismisses`、`HarnessContextMenuInteractionTest`、`HarnessPopoverPositionTest`、`HarnessComponentModelsTest`）：**23/23 通过**（`HarnessComponentInteractionTest` 其余 7 个 `queuedMenuSelectionRejects*` 用例仍存在上文记录的既有未附着 Modifier 失败）。
  - `shared`（`GitChangesPanelTest`）：**7/7 通过**。
  - `jvm-app`（`GitSettingsRouteInteractionTest` 9 个 workspace/分支/选项/作用域用例 + `GitChangesPanelInteractionTest` 8 项 + `DesktopGitBackendTest` 10 项）：**27/27 通过**；新断言覆盖 hover 展开、移回「未提交」关闭子菜单、hover 后点击保持展开、Esc 关闭不发请求、重开纯键盘 `Down×2 → Enter → Left → Right → Down×3 → Enter` 选中完整 `refs/heads/feature-test`、重开核验子项选中状态及切回「未提交」清 `baseRef` 并保留 diff 选项。注：`GitSettingsRouteInteractionTest` 另有两个与本改动无关的既有失败（`newTabChangesCreatesAndReusesWorkspaceTabWhileConversationStaysSelected` 关闭 Changes tab 后未重开即点击刷新；`transcriptRevealOpensOwnedChangesAndRetainedActionCannotCrossThreadOwner` 夹具使用字面 `\\n` 且仅标 staged 改动）。全套测试未运行。
- **单端 Compose 诊断截图（非同态原生视觉验收）**：经生产路由 `populatedWorkspaceChangesUsesContinuousDiffAndRightFileLane` 导出并打开复核 `build/replica/changes-branch-submenu-diag-20261205-v2/`：`source-menu.png`（202 × 104，SHA-256 `abe8f144ebb52a17473fef69cdbd1c94722f938feab5010dd27a30a1f5920958`）与 `branch-menu.png`（264 × 92，SHA-256 `9b9906d57677bf34d8d372346c96d27eea6fa33a93fe9c67059cdf4d0b1fee49`；截断修正前初版 `changes-branch-submenu-diag-20261205/branch-menu.png` 为 264 × 258，存在 10 行换行与 48dp 左侧空槽）。当前两图无遮挡、无多行溢出；但仍为单端合成路由诊断图，同态原版配对与原生窗口视觉验收仍为 `PENDING` / `BLOCKED`（待可访问原版桌面端补采）。

## 采集、导出与离线验收

1. **采集原版。** 在已启用 CDP 的 Codex 桌面端打开带有可用模型和推理滑杆的空白 composer，把菜单保持关闭。默认连接 `http://127.0.0.1:9222`，也可用 `CDP_URL`（仅本机）和 `CDP_TARGET` 指定页面。采集只打开菜单、移动指针并退出菜单。

   ```sh
   node scripts/replica/extract.mjs ping
   node scripts/replica/extract.mjs composer build/replica/reference-light
   # 可选：独立采集当前主题的 CSS tokens；它们不是此菜单的验收输入。
   node scripts/replica/extract.mjs tokens light build/replica/tokens.light.json
   ```

   采集命令要求新路径。选择器在 [selectors.json](../../scripts/replica/selectors.json)。`tokens` 核对当前主题，只导出原版页面根节点计算后非空的 CSS 自定义属性及采集环境。它用于查找主题数值，不会覆盖组件局部变量、状态样式或 Compose 实际渲染。不要用 Kotlin 源码中是否出现某个颜色字面量来验收：同值可能用于别的主题或部件，实际颜色也可能由语义色或计算得出。组件仍以实际渲染证据验收。

2. **导出复刻端。** 使用基准里的主题、窗口大小、模型标签、选中模型和推理滑杆位置渲染真实的 Compose 菜单；不连接后端。每次导出指定一个新的实际结果目录。

   ```sh
   REPLICA_BASELINE="$PWD/build/replica/reference-light" \
   REPLICA_ACTUAL="$PWD/build/replica/actual-light" \
     ./kotlin test -m shared -p jvm --include-classes=im.hikaru.harness.client.app.ComposerReplicaDumpTest
   ```

3. **离线验收。** 这一步不连接 CDP、不执行 Kotlin 测试，也不写入基准。更新 Compose 后只需重新执行第 2、3 步。

   ```sh
   npm ci --prefix scripts/replica
   node scripts/replica/verify.mjs build/replica/reference-light build/replica/actual-light
   ```

   `report.md` 写在实际结果目录中。通过条件是菜单尺寸、已测部件的相对位置和尺寸在 1 CSS px 内，且实际截图在指定部件内有可见的悬停变化。跨应用像素差异默认只报告；可选 `--strict-pixel 0.08` 会要求每张图的差异不高于 8%，尺寸或密度不同时也会失败。退出码 `0` 为通过，`1` 为存在差异，`2` 为用法或证据问题。

上述默认/悬停用例只检查打开后的两层菜单。`default` 时指针在被测控件外，`hover` 时分别停在推理旋钮和第一条模型行上；不实际选择模型、调整强度或发送请求。原版实测：指针在滑轨其他位置时旋钮保持 28 px，进入旋钮后放大到 32 px；模型行悬停时出现浅色背景。浮层在整窗的绝对位置、行外提示、键盘切换和其他主题需要另行验证。

2026-11-20 手动验收（亮色、2554×1317、DPR 1）：模型列表、推理强度菜单各通过 `default` 和 `hover`。四张截图的像素差异为 1.60%–4.42%，均通过 8% 严格模式。共享 JVM 测试通过 7 项；本机结果在 `build/replica/actual-light-final/report.md`。

## 通用组件入口（增量扩展）

需要菜单之外的证据时，使用 [组件采集与比较](replica-components.md)：`extract.mjs find` 搜文字／aria／title／testid，`inspect` 有界查看 DOM，`component` 按独立 `replica-selectors/v1` 配置采集 root、parts 与真实 default／hover／focus 状态。继续使用本机 CDP 与显式目标选择，不增加浏览器依赖；旧 `ping`／`tokens`／`composer` 和 `selectors.json` 不变。

组件证据为独立 `replica-component/v1`，由 `verify-components.mjs` 离线读取；严格像素模式缺图、坏图、尺寸或密度不匹配都不通过。原版选择器和基准必须实采，不提供猜测选择器。已接通的 `ComposerComponentDumpTest` 用真实 composer 和已有加号按钮语义导出三状态；无基准时输出明确标为 **probe**，比较器拒绝把它当原版或配对实际结果。它只证明导出链路可用，不改变模型／推理菜单收口结论。

现有 `cycle.mjs` 的 `p0`／`extended`／`menus` 范围保持不变；新组件暂用显式 `./kotlin test` 加独立比较，不增加无人值守循环或未建立原版基准的 suite。任务沿用 Kaneo HARNESS-76；命令、schema、行为观察清单及本轮验证索引见组件文档。

## 工具选择与行为采证

- **原版 Codex：** 用 CDP 读 DOM、计算样式、几何、截图与过渡，并驱动任务所需的交互。只有原生菜单、系统对话框、窗口拖动等 CDP 够不到的路径才使用系统无障碍或人工操作。在已交办的复刻任务内，可为触发测试界面状态发送测试消息、创建／切换／可恢复地清理专用测试会话、调整并恢复相关设置、运行测试任务，不必逐步再问；优先隔离测试数据。记录触发步骤、副作用、清理或恢复方法及结果。真实用户数据删除、不可逆操作、凭据、费用或账号操作仍需确认。通过 `Runtime.evaluate` 临时修改 DOM／CSS 时，先明确恢复步骤，用后无论成功失败都恢复，继续采证前复核。
- **Harness：** 调试运行中的预览或完整窗口时优先用 [Compose Hot Reload MCP](compose-hot-reload.md)，确认已连接，再按语义树定位。悬停、键盘、拖拽或多状态回归优先用可重复的 Compose UI 测试；测试导出仍是离线组件比较的输入，不由 MCP 截图替代。系统对话框、窗口装饰、系统快捷键等需要真实 OS 窗口的路径，按 [原生窗口验收](native-window-acceptance.md) 手动验证。使用系统工具时记录为什么主工具不够，动作后用语义树、可见状态或原生窗口证据确认结果，不只记录点击成功。
- **行为记录：** 在现有组件参考文档或验收记录中按组件记下原版版本、主题与初始条件、触发方式（含实际键鼠动作）、前后状态、实测动画时长与缓动、相关键盘路径或边界条件，并附证据路径。有副作用的操作同时记录实际动作及清理或恢复结果。未观测到的细节标为「待验证」并写明缺什么证据，不以推断填入 spec；已确认无动画与未测动画要区分。Composer 的状态与剩余项统一记在 [Composer 验收记录](composer-acceptance.md)。

## 交互验收要覆盖状态过渡

静态菜单截图通过后，仍需按原版的操作顺序验证选择过渡。先记录起始模型、能力、当前档位和菜单，再记录每次动作及动作后的状态。入口打开、列表选中和关闭后重开是不同路径，不能相互替代。

空等级场景的最小验收矩阵如下；这是本次合成场景实测的行为，更新原版版本后需重新核实：

| 起始状态 | 动作 | 应检查的结果 |
|---|---|---|
| 有等级模型的推理菜单 | 打开模型列表，选择空等级模型 | 列表保持打开，选中标记更新，无滑杆 |
| 空等级模型的列表 | 直接选择有等级模型 | 直接进入推理菜单，滑杆恢复，无需额外点击入口 |
| 空等级模型，菜单关闭 | 点击入口 | 直接进入模型列表 |
| 上一步重新打开的列表 | 选择有等级模型 | 同样直接恢复推理菜单与滑杆 |
| 恢复后的推理菜单 | 调整档位 | 语义值与可见文案一起变化，证明滑杆可操作 |

回归测试应验证两条切回路径及 Escape 关闭行为。菜单去向应根据所选模型经过现有能力/选项解析后的状态确定；机械地退回旧弹层栈一层，会让结果取决于列表从哪里打开。

导出必须直接记录动作后的实际状态。不得为了取得目标截图，静默补点入口、重开菜单或设置内部状态。探索时若确需补操作，要保存动作记录并明确标注，例如 `reopenedAfterSelection=true`；该截图只能证明重开后的状态，不能证明选择过渡一致。修复后移除补操作，再用新目录导出。

默认/悬停与选择后的焦点状态也需区分。鼠标移出后，键盘或点击焦点仍可能保留行高亮；不要仅凭指针位置把它标为默认状态。

## 无真实样本时使用可恢复的合成场景

优先找实际声明该能力的模型。找不到时记录“真实模型未验证”；在已交办测试范围内可用可恢复的 CDP 注入补采场景，结果必须标注 `synthetic`，不能当作真实供应商能力。

注入应作用于上游模型查询或能力归一化之前的数据入口，让原版自身逻辑决定菜单行为。记录注入位置、模型 ID、修改字段、原值和恢复方法；结束后恢复并核对。直接改 DOM 或隐藏滑杆只能制造外观，不能证明空等级能力的交互行为。

Compose 导出读取同一份模型清单和初始状态，记录基准 `scenario.json` 的 SHA-256，防止错配。完整应用使用新的本机 APFS 临时 `--home`，配置文件权限为 `600`，使用假凭据和本机无效端点，避免发起推理请求。当前配置校验拒绝空数组；完整应用测试用 `reasoningEfforts: false` 表达禁用，最终仍须从 UI 核对是否得到空等级状态。

空等级场景的独立导出与离线比较命令如下。`reference-empty` 必须是已经采集、明确标注合成场景的证据目录；`actual-empty` 每次使用新目录。这组命令不负责原版注入或恢复。

```sh
REPLICA_EMPTY_BASELINE="$PWD/build/replica/reference-empty" \
REPLICA_EMPTY_ACTUAL="$PWD/build/replica/actual-empty" \
  ./kotlin test -m shared -p jvm \
  --include-classes=im.hikaru.harness.client.app.ComposerEmptyReasoningDumpTest
```

导出完成后，另行执行：

```sh
node scripts/replica/verify-empty-reasoning.mjs \
  build/replica/reference-empty build/replica/actual-empty
```

该专用比较器使用 1 CSS px 几何容差和 8% 像素阈值，与上面的通用比较器默认模式不同。图片尺寸或密度不同时会记录未做像素比较；不能把未比较当作像素通过。

## 完整应用验证与证据质量

组件导出通过后，在完整 `jvm-app` 使用临时配置重复关键动作，验证实际模型选择和推理选项状态接线。按 [Compose Hot Reload 工作流](compose-hot-reload.md) 启动；需要活体窗口操作时先确认连接，未连接先自主排障，文档维护和离线验收无此前置条件。现有启动器保持 `buildContinuous=false`、关闭源码监听，按需调用 `reload`；无需为自主多轮修复调整编译配置或启用 watcher／后台常驻循环。有限轮次测试脚本本身不操作此完整应用窗口。只有实际调用并确认成功的 `reload` 才计为热更新验证，重新构建启动后的验证要单独说明。

完整应用 MCP 截图、语义树和操作记录保存到独立目录，例如 `build/compose-hot-reload/<本轮目录>/`，不作为组件复刻像素比较器的输入。采集结束后可另行执行只读证据的离线核对，检查菜单类型、选中项、滑杆值和操作顺序。

- 每步使用新读取的语义树定位节点，动作后等待界面稳定，再保存截图和树。工具返回点击成功还不够，需核对预期状态确实发生。
- 截图必须打开查看。macOS 上 MCP 截图可能包含遮挡目标窗口的 IDE 或其他窗口；先置前，必要时临时置顶，再重采。报告指出哪些图片无效、哪些是最终证据，不把语义正确当作截图有效。
- 滑杆除了“存在”，还应实测可调整。MCP 若不支持所需动作，可对测试进程发送一次性 AWT 输入，并记录方式；用语义值和可见文案确认，不能只凭输入调用成功。
- 记录同一 JVM、窗口及操作序列。选择前后相同的 popup ID 可辅助证明弹层连续性，但还要检查菜单内容变化和中间没有补点入口。
- 模型数量、标签、窗口、主题和密度影响布局。两个模型的完整应用列表为 254×92，16 个模型的组件列表为 254×320；只能在等价条件下比较几何和像素。
- 测试结束正常关闭临时窗口，保留配置和证据路径。需要证明未改范围时，对基准及构建配置做前后哈希核对。

## 报告按修复范围给结论

分别报告交互测试、组件导出、离线差异、完整应用验证（注明操作方式）和热更新结果。导出成功只表示证据已生成。完成本轮验收需要范围内约定的检查通过（比较器退出码为 `0`，并单独确认适用的人工关卡）；未测的主题、状态或路径不算通过。把结果、报告路径和未覆盖项写进现有验收记录。

若不通过，先检查退出码和标准错误（stderr）。两个比较器遇到证据无效、缺失或不匹配时，都可能在生成 `report.md` 前以退出码 `2` 退出。仅当本轮运行生成了 `report.md` 时才读取，不要使用上轮遗留的报告。证据缺失或不匹配时先补齐证据；确认为实现差异时，在已交办范围内自主修复，用新目录重新导出，再对同一份基准复验。单次脚本因失败／DIFF／超时退出不是整个任务的停止条件；遵守约定的预算与轮次，三种实质不同方案仍失败时按上面的阻塞规则处理，不靠删检查、放宽阈值或改写基准取得通过。若原版版本或采集条件确需改变，说明原因并另存一份重新采集的基准。已按约定收口的差异保留报告，不翻修像素、不把 DIFF 记成 PASS。

历史阶段记录（2026-11-21，仅选择过渡修复时，非当前收口版本）：空等级选择后的列表尺寸为 254×320、菜单像素差异 4.38%；切回支持模型后直接恢复 254×96 推理菜单、菜单像素差异 6.58%。当时整体为 `DIFF (10 checks)`，入口尚未补“中”。后续已修正文案及显示／请求分离，并扩展默认／悬停状态数；最新结论及保留差异见 [收口记录](composer-acceptance.md)，不同轮次的差异条数不能直接当作回归数量比较。按用户指定范围保留的差异仍应列出，不删除检查或放宽容差。

本机历史证据：`build/replica/composer-synthetic-empty.Fl5fcZ/actual-transition-fix/report.md` 和 `build/compose-hot-reload/full-app-empty-transition.6tzpgmej/report.md`。这些构建目录可能被清理；本文保留可复用的方法和结论，具体版本、配置与截图以该轮证据为准。
