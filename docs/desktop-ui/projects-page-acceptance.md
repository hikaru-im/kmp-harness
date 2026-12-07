# 本机项目页验收记录

## HARNESS-89 · E1 原版探索 · 2026-12-05

采集对象为本机 Codex `26.1123.101703`（build `33106`）。通过 `127.0.0.1:9222` 对 `app://-/index.html` 发出鼠标及键盘事件，读取 DOM、计算样式和截图。视口为 2560 × 1214 CSS px，DPR 1，深色，`zh-CN`。截图和测量 JSON 位于本机 [captures/projects-page-2026-12-05](captures/projects-page-2026-12-05/)，受仓库 `.gitignore` 管理。它们是 E1 行为采证，配对的组件选择器、Compose 导出与离线比较列在后续关卡。

当前安装包的 `webview.asar` 中，`webview/assets/async/4948.f0c7a81748.js` 导出 `ProjectsIndexPage`，SHA-256 为 `84bc5c2b755781bdbf1978538e7c7575574fbe3377d979e02260cfd3964e055a`。源码补充说明了 `680px` 断点及项目行的双击分支。当前实测页面的表头为「名称」「更新时间」，与旧版还原文件中的 `Sources` 列不同。

### 布局与选择器

| 部位 | 选择器或定位步骤 | 实测 |
| --- | --- | --- |
| 项目入口 | 左 Rail 的「项目」按钮 | 点击进入列表。列表态无 Home 项目导航列 |
| 空列表 | 可见 `h1`「项目」以及文本为「新建项目」的按钮 | 主内容按 1440px 居中，上方标题和说明区宽 1344px。内容区中央只有新建按钮，约 110 × 32px，无搜索框 |
| 非空列表 | `[data-projects-header]`、`[data-projects-rows]` | 标题 24px、字重 500。搜索与「创建」同处标题右侧。表头高 40px，文字 12px / 18px。列宽为剩余宽度、64px、128px，列间距 16px。更新时间默认排序箭头朝下 |
| 项目行 | `[data-project-row-wrapper] > [data-project-row]` | 行高 70px，文字 14px / 21px。左侧标记、项目名和展开箭头，中间更新时间，右侧项目操作、置顶和新聊天。悬停出现圆角背景和行尾控件 |
| 展开区域 | `[data-project-row-wrapper]` 内的 `button[aria-label="展开/折叠项目"]` 及其 `aria-expanded` | 点击项目行空白处切换展开，同一列表内显示「暂无聊天」。单行含展开区从 71px 增至 112px。双击项目名同一行的空白区域进入项目新聊天 |
| 搜索 | `input[placeholder="搜索项目"]`、`button[aria-label="清空搜索"]` | 命中名称保留该行。无匹配时保留两列表头，行区显示居中「没有项目」。清空入口在搜索框内 |
| 表单 | 可见 `[role="dialog"]`、其中的 `input[aria-label="项目名称"]` | 新建面板 520 × 327px、圆角 20px，打开后名称字段取得焦点。编辑面板 520 × 308.56px。两者都把源文件夹作为独立一组。编辑还提供「添加文件夹」和「移除本地项目」 |
| 项目菜单 | `button[aria-label="项目操作"]`、可见 `[role="menu"]` | 菜单宽 160px，包含新聊天、置顶项目、编辑项目、归档聊天、移除项目。此次无聊天，归档项禁用。确认框 420 × 158px，文案说明移除的是项目登记，文件和已有聊天保留 |

行尾动作的可见性由悬停截图确认。按钮自身计算样式的 `opacity` 在两态均为 `1`，该值无法描述祖先对显示效果的影响。窄窗的隐藏策略取自当前 bundle，实际阈值、焦点环与过渡时长待采。

### 交互与实体边界

- 初始空列表点击「新建项目」后，直接提交空表单。应用异步生成 `New project`，未观察到必填校验错误，也未手动选取源文件夹。编辑表单随后展示了名为 `New project` 的源条目。没有打开该条目确认磁盘路径或来源。编辑保存后，列表显示 `Harness E1 Synthetic Project`，源条目仍显示原名。
- 在该测试行验证了展开、名称搜索与清空、切换名称排序、置顶及取消置顶。仅有一行，排序方向的箭头已观察到，实际行序变化需要多行数据。打开移除确认后点击取消，原记录仍在。
- 双击测试行后，主面显示带该项目名称的空白聊天输入框，项目栏显示「此计算机」。从 Rail 返回后仍只有一个测试项目，展开区在采证时为空。没有发送消息。
- 此次遍历的项目详情分布在行内聊天区、编辑弹窗和项目预选的聊天页。Harness `LocalProjectDetailPage` 可继续承载已登记目录和关联会话。原版行内状态可作为列表对齐依据。
- 当前窗口的创建、编辑与聊天入口只实测到设备、源文件夹和选中的项目。项目与 `local-environments`、Git Worktree 的绑定或选择规则仍待核实。Harness 项目按现有契约用登记目录作为新会话 `cwd`。后续界面应基于真实 Harness 数据呈现路径、关联会话及可用动作。更新时间、会话活跃状态和环境关系均需独立数据依据。[项目契约](projects-local-implementation-contract-2026-10-07.md) · [Worktree 环境设置证据](reverse-engineering/worktree-env-settings-contract-2026-10-11.md)

### 源文件夹保存与重开

在同一版本、窗口与主题下，由用户通过原生选择器选中专用空目录，再用 CDP 操作编辑弹窗。选回的目录作为第二个源条目出现，原条目 `New project` 标为「主要」。双源编辑器尺寸为 520 × 356.56px，圆角 20px。悬停第二行出现按钮「设为主要」，其可访问名称为「将 harness-projects-e1.sxQtSaSI 设为主要」。点击后该行移到首位并获得「主要」标记，原条目移到第二位。

点击「保存」在编辑器上方打开 400 × 280px、圆角 16px 的「信任此文件夹吗？」弹窗。弹窗只列出这次选中的空目录。点击「取消」关闭信任弹窗并保留编辑草稿。重新点击「保存」再选择「信任文件夹」后，两层弹窗关闭，项目列表的更新时间显示「刚刚」。通过「项目操作 → 编辑项目」重新打开，两条源目录及其顺序保留，测试目录仍为「主要」。这里验证的是关闭后重开编辑器的保存结果。

搜索测试目录名称中的 `sxQtSaSI` 或完整路径 `/private/tmp/harness-projects-e1.sxQtSaSI` 都能匹配项目。行尾「在项目中开始新聊天」打开预选该项目的输入框并聚焦文本区。位置菜单在本次的非 Git 目录场景中只显示「此计算机」。切换项目的菜单项仍显示 `New project` 作为副文案。这个显示值来自界面观察，实际会话 `cwd` 需要通过独立验证确定。此次聊天停在输入框，发送次数为 0。

Harness 的单目录编辑可参考原版的「源文件夹」分组、选择后保存和重开校验。多源顺序、主目录标记以及独立信任弹窗是原版实测行为，属于 Harness 当前单目录契约之外的能力。目录验证与首次新会话的实际 `cwd` 应沿用 Harness 的现有契约。

### 状态覆盖账本

原版证据名对应采集目录下的 `.png` 和 `.json`。`empty-dark-2560x1214` 的几何由本页根据早一轮截图整理。完整窗口一列指 Harness 原生配对核验。Compose 中仅走通部分动作的格子仍标为 PENDING。

| ID | 状态或动作 | 原版证据 | Compose | 离线比较 | 完整窗口 | 结论 | 任务 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| P-E1-01 | 无项目 → 从 Rail 打开列表 | PASS · `empty-dark-2560x1214` | PASS · JVM 空态截图 + 2560×1214 Shell 宽度测试 | DIFF · `list-empty` 整窗 1.30% / 内容区 0.32%（原 1.21% / 0.23%，含 1179px 高度截断） | DIFF · 内容列已恢复 1344px（`x=632`），余留差异为 Rail 入口在「更多」菜单与原版左 Rail 亮度差 | OPEN | HARNESS-89 / 91 |
| P-E1-02 | 点击新建 → 名称字段自动聚焦 → 空提交 | PASS · `e1-create-default`、`create-open`、`create-name-entered`、`create-canceled`、`create-reopened` | PASS · JVM 聚焦、保草稿恢复与取消清空 | DIFF · `create-empty-open` 整窗 0.97% / 弹窗 6.10%（居中 6.08%，原 9.39%）；`create-open` 1.11% / 6.10%（原 9.38%） | DIFF · 520px 统一弹窗、`×` 关闭、名称聚焦、无效路径报错保留草稿并允许修正重提、取消重开清空均已实跑通过；保存需路径非空属单目录契约 | OPEN | HARNESS-89 / 91 |
| P-E1-03 | 非空列表 → 悬停项目行 | PASS · `list-default`、`list-hover` | PASS · `projects-row-post-fix` | DIFF · 行报告 1.11% / 1.09%；整窗 `list-default` 0.21%（原 0.27%）/ `list-hover` 0.43% | DIFF · 整窗列表与行宽已恢复 1344px（`x=632..1976`），表头底线、常显行尾操作与悬停展开箭头已对齐；无更新时间/置顶属契约差异 | OPEN | HARNESS-89 / 91 |
| P-E1-04 | 单击项目行 → 展开空聊天区域 | PASS · `list-expanded` | PASS · JVM 指针展开 | DIFF · `list-expanded` 整窗 0.22% / 内容区 0.20%（原 0.39% / 0.38%） | DIFF · 1344px 整窗下展开与收起动作通过 | OPEN | HARNESS-89 / 92 |
| P-E1-05 | 名称查询命中 → 无匹配 → 清空 | PASS · `search-match`、`search-no-results`、`search-cleared` | PASS · JVM 名称搜索、无匹配、清空及焦点/排序/展开保持 | DIFF · 整窗 0.22% / 0.17% / 0.22%（原 0.28% / 0.24% / 0.28%） | DIFF · 切页残影已消除，搜索与清空全过程保留输入焦点、名称排序和展开状态 | OPEN | HARNESS-89 / 91 |
| P-E1-06 | 选择「名称」排序 | PASS · `sort-name`，多行顺序待验证 | PASS · JVM 两行升序和降序 | DIFF · `sort-name` 整窗 0.22% / 内容区 0.20%（原 0.28% / 0.27%） | DIFF · 1344px 整窗排序切换及搜索后保持已验证，缺少「更新时间」列属契约差异 | OPEN | HARNESS-89 / 91 |
| P-E1-07 | 打开行菜单 → 编辑 → 保存名称 | PASS · `row-menu`、`edit-open`、`edit-name-entered`、`edit-canceled`、`edit-reopened`、`edit-saved-reopened` | PASS · JVM 更换目录与详情 | DIFF · `row-menu` 0.32%（原 0.40%）；`edit-open` 1.61% / 弹窗 9.65%（原 3.09% / 20.76%） | DIFF · 行菜单锚点已对齐 1344px 行尾；520px 统一弹窗支持只读名称展示与单目录更换（无改名），取消/重开/报错保草稿/保存重开均已实跑通过 | OPEN | HARNESS-89 / 92 |
| P-E1-08 | 双击项目行 → 打开预选项目的聊天输入框 | PASS · `double-click-composer` | PASS · JVM 双击回调 | DIFF · `double-click-composer` 整窗 4.82% / 内容区 5.05%（原 5.11% / 5.35%） | DIFF · 实测双击预选 `Harness E1 Synthetic Project`，但输入框居中且标题显示应用名而非项目名 | OPEN | HARNESS-89 / 92 |
| P-E1-09 | 置顶后恢复为未置顶 | PASS · `e1-project-pinned`，取消后按钮恢复「置顶项目」 | N/A | N/A | N/A · 原版独有 | CLOSED | HARNESS-89 |
| P-E1-10 | 打开移除确认后取消 | PASS · `remove-confirmation`、`remove-canceled` | N/A | N/A | N/A · 原版独有 | CLOSED | HARNESS-89 |
| P-E1-11 | 添加文件夹 → 用户选择目录 → 信任并保存 → 重开 | PASS · `e1-source-selected`、`e1-source-trust`、`e1-source-save-result`、`e1-source-reopened` | PASS · JVM 绝对路径替换 | DIFF · `edit-saved-closed` 1.18% / 内容区 0.19%；`edit-saved-reopened` 1.62% / 弹窗 9.67%（原 3.11% / 20.84%） | DIFF · Harness 以单目录绝对路径保存/重开校验通过（`revision=2`）；原生目录选择器与信任弹窗属原版独有 | OPEN | HARNESS-89 / 92 |
| P-E1-12 | 长路径、已有聊天、加载或保存失败 | PENDING · 原版保存中 spinner 已采（`edit-saved`） | PASS · JVM 长路径滚动/复制 + 无效目录报错保草稿回归 | PENDING · 无配对原版失败态 | PARTIAL · 实跑已验证新建与更换目录的无效路径报错保留草稿并支持修正重提 | OPEN | HARNESS-89 / 91 / 92 |
| P-E1-13 | 项目对本地环境与 Worktree 的实际选择或绑定 | PENDING · 非 Git 目录场景的位置菜单显示「此计算机」 · `e1-source-composer-location` | PENDING | PENDING | PENDING | OPEN | HARNESS-89 |
| P-E1-14 | 窄窗、浅色、键盘展开和可见焦点 | PENDING · E2 采证 | PASS · JVM 600×800 生产 Shell 窄窗可操作性回归 | PENDING · 无原版窄窗/浅色基准 | PENDING | OPEN | HARNESS-93 |
| P-E1-15 | 双源列表 → 悬停第二个源 → 设为主要 | PASS · `e1-source-hover`、`e1-source-primary-before-save`、`e1-source-reopened` | N/A | N/A | N/A · 原版独有 | CLOSED | HARNESS-89 |
| P-E1-16 | 取消信任后回到编辑草稿 | PASS · `e1-source-trust-canceled` | N/A | N/A | N/A · 原版独有 | CLOSED | HARNESS-89 |
| P-E1-17 | 按源目录名与完整路径搜索 | PASS · `search-directory`、`e1-source-path-search` | PASS · JVM 目录片段和完整路径搜索 | DIFF · `search-directory` 整窗 0.20% / 内容区 0.19%（原 0.26% / 0.25%） | DIFF · 实测搜索 `sxQtSaSI` 命中单条项目且无切页残影 | OPEN | HARNESS-89 / 91 |
| P-E1-18 | 从绑定目录的项目进入新聊天并打开项目选择器 | PASS · `e1-source-composer`、`e1-source-composer-project-menu` | PASS · JVM 路由与真实 `cwd` | PENDING · 选择器菜单整窗未配对 | PARTIAL · 实测行菜单「在项目中开始新聊天」（`menu-composer`）预选项目 | OPEN | HARNESS-89 / 92 |

Codex 已回到未筛选的项目列表。保留未置顶的 `Harness E1 Synthetic Project`，其主要源为本次信任的专用空目录 `/tmp/harness-projects-e1.sxQtSaSI`。

## HARNESS-90 / 91 / 92 · 第一轮实现与配对

原版基准使用 [项目页 selectors](../../scripts/replica/projects-page.selectors.json)。在深色、`zh-CN`、2560 × 1214、DPR 1 的项目列表中保留一条未展开的测试项目。采集器从默认、悬停和焦点状态记录名称表头，从默认和悬停状态记录项目行。两套结果在 [本机 reference 目录](../../build/projects-reference.GaGcHS/)，各含带来源、采集环境和图片 SHA-256 的 `component.json`。采集过程中未写入项目或发送聊天。焦点通过 DOM 请求，键盘 Tab 顺序仍待验证。

用现有单目录契约实现空态、标题栏搜索、名称排序、行内展开、双击开始聊天、行尾操作及详情。项目记录缺少更新时间与置顶字段，列表只显示名称列，初始顺序沿用登记顺序。更换目录沿用已有的绝对路径输入和目录校验。编辑名称、多源及信任弹窗超出当前契约。窄窗优先保证可操作，现阶段沿用 Harness 的标题栏换行及行尾动作可见策略。

### 复跑项目行配对

从仓库根目录运行。`node` 需要 22+，并安装 `scripts/replica` 的锁定依赖。先按上述条件打开原版，然后采集到新的目录。

```bash
project_replica_dir=$(mktemp -d "$PWD/build/projects-reference.XXXXXX")
node scripts/replica/extract.mjs component scripts/replica/projects-page.selectors.json \
  projects-list-row "$project_replica_dir/projects-list-row"
```

```bash
REPLICA_PROJECTS_ROW_BASELINE="$project_replica_dir/projects-list-row" \
REPLICA_PROJECTS_ROW_ACTUAL="$project_replica_dir/actual-row" \
  ./kotlin test -m shared -p jvm \
  --include-classes=im.hikaru.harness.client.app.ProjectsRowReplicaDumpTest
```

```bash
node scripts/replica/verify-components.mjs "$project_replica_dir/projects-list-row" \
  "$project_replica_dir/actual-row" "$project_replica_dir/report-row"
```

`ProjectsRowReplicaDumpTest` 用单个 synthetic 项目驱动生产 `LocalProjectsPage`，按原版基准的 viewport、主题和 DPR 导出截图及语义几何。行宽、高度、项目名分组位置可用原比较器核验。表头的 Compose 配对及原生完整窗口验收仍待完成。

### 本轮结果

- JVM 桌面定向检查 25/25，通过列表布局、空态与无结果、名称与目录搜索、排序、行内聊天、双击回调以及登记至项目详情再发起会话的生产路由。四组宽窄与主题组合使用 synthetic 本机目录，验证实际创建请求的 `cwd`，以及首条消息发送前 membership 已持久化。双击已验证调用正确项目的开始动作，仍待在原生整窗验证从该入口打开输入框。
- JVM shared 检查 11/11，通过项目行导出和 10 项项目控制器回归。已查看 [Compose 空态](../../build/projects-reference.GaGcHS/compose-screenshots/ProjectsEmpty-1440x900-dark.png)、[无搜索结果](../../build/projects-reference.GaGcHS/compose-screenshots/ProjectsNoResults-1440x900-dark.png)、[窄窗详情](../../build/projects-reference.GaGcHS/compose-screenshots/DetailNoMembership-600x800-light.png) 和 [项目行悬停](../../build/projects-reference.GaGcHS/actual-row-final/projects-list-row.hover.png)。
- [项目行离线报告](../../build/projects-reference.GaGcHS/report-row-final/report.json) 为 `DIFF`。默认和悬停状态的行宽同为 1344px，行高同为 70px。名称分组原版 1120px，Harness 1268px。Harness 将缺少更新时间和置顶时释放的宽度留给项目名称。像素差比率分别为 1.11% 和 1.15%，仅供观察。基准与容差均保持原值。
- 原版对多行排序、窄窗、浅色、键盘焦点、更多聊天状态和 Git Worktree 的验证仍待补采。Kaneo HARNESS-90、91、92 保持进行中。

## HARNESS-91 / 92 · 整窗与对话框逐像素验收 · 2026-12-06

### 采集方式与环境

- 对比基准为统一内容区 `2560 × 1214`、DPR `1`、深色主题。原版取自本机 `/Applications/ChatGPT.app`（`26.1123.101703` build `33106`）通过 CDP `Page.captureScreenshot` 采集的 `reference/` 与 `docs/desktop-ui/captures/projects-page-2026-12-05/`；Harness 取自独立数据目录 `/tmp/harness-projects-window-home.cYClXS` 下实跑的桌面进程，无消息发送，探索结束后双方均已恢复至单条 `Harness E1 Synthetic Project`（根目录 `/private/tmp/harness-projects-e1.sxQtSaSI`）。
- **启动与截图降级说明**：优先尝试 `scripts/compose-hot-reload/run.sh app` 时，Amper 在 `provideJdk25-alwaysProvision-distributions-jetbrains` 触发网络拉取并因 `java.net.SocketException: Connection reset` 失败；同时本机 macOS 屏幕录制、辅助功能与合成事件预检均为 `false`。因此改用文档规定的标准桌面启动 `./kotlin run -m jvm-app --no-compose-hot-reload -- --home /tmp/harness-projects-window-home.cYClXS --window-size 2560x1214 --theme dark`，并通过进程内附加驱动遍历所有可见 Swing/Compose `SkiaLayer.screenshot()` 合成 2560 × 1214 PNG。实测 `HarnessDialog`、`DropdownMenu` 均绘制在主 `ComposeWindow` 的同一 `SkiaLayer` 内，弹窗遮罩、焦点框、报错提示和菜单项均完整呈现在实际截图中。
- 全部证据、差分图与数值报告位于本机忽略目录 [projects-window-2026-12-06.31Q2Xp](../../build/replica/projects-window-2026-12-06.31Q2Xp/)，汇总报告为 [report.json](../../build/replica/projects-window-2026-12-06.31Q2Xp/report/report.json)（schema `replica-window-audit/v1`，Pixelmatch `threshold: 0.1`，`report-only`，含每张原版与实际 PNG 的 SHA-256）。整窗逐像素结果与组件级 `ProjectsRowReplicaDumpTest` 分开记录，不互相替代。

### 配对整窗差分结果（21 组，全部 2560 × 1214 · DPR 1）

内容区指排除左侧 Rail（`x < 60`）与顶部工具栏（`y < 40`）后的 `2500 × 1174` 区域；对话框状态另增居中 `800 × 520` 弹窗裁剪区差分（`x=880, y=350`）。

| 状态 | 类别 | 整窗差异 | 内容区差异 | 弹窗区差异 | 说明 |
| --- | --- | --- | --- | --- | --- |
| `list-empty` | 列表 | 1.21% | 0.23% | — | 空列表整窗（原版空态左 Rail 亮度不同，主内容受 Shell 限宽右移） |
| `create-empty-open` | 对话框 | 1.38% | 1.43% | 9.39% | 空态点击新建，名称字段聚焦 |
| `list-default` | 列表 | 0.27% | 0.25% | — | 单条项目默认态（原版内容宽 `1344px`，Harness 被 Shell 截为 `640px`） |
| `list-hover` | 列表 | 0.37% | 0.36% | — | 悬停项目行 |
| `list-expanded` | 列表 | 0.39% | 0.38% | — | 单击项目行展开空聊天区（「暂无聊天」） |
| `sort-name` | 列表 | 0.28% | 0.27% | — | 点击「名称」列头排序 |
| `search-match` | 列表 | 0.28% | 0.27% | — | 输入项目名命中单行 |
| `search-directory` | 列表 | 0.26% | 0.25% | — | 输入源目录片段 `sxQtSaSI` 命中单行 |
| `search-no-results` | 列表 | 0.24% | 0.22% | — | 输入 `no-match` 显示「没有项目」 |
| `search-cleared` | 列表 | 0.28% | 0.27% | — | 清空搜索恢复单行 |
| `row-menu` | 菜单 | 0.40% | 0.40% | — | 打开行尾操作菜单（原版 5 项，Harness 3 项，横向错位） |
| `create-open` | 对话框 | 1.55% | 1.62% | 9.38% | 非空列表点击「创建」打开新建对话框，名称字段聚焦 |
| `create-name-entered` | 对话框 | 1.57% | 1.64% | 9.51% | 输入 `Harness Window Audit Fixture` |
| `create-canceled` | 对话框 | 0.26% | 0.25% | — | 点击取消/关闭返回列表，未新增记录 |
| `create-reopened` | 对话框 | 1.55% | 1.62% | 9.38% | 取消后重开，旧草稿已清空并重新聚焦名称字段 |
| `edit-open` | 对话框 | 3.09% | 3.25% | 20.76% | 打开编辑弹窗（原版含名称+双源+移除；Harness 仅单目录「更换项目目录」） |
| `edit-canceled` | 对话框 | 0.28% | 0.26% | — | 取消编辑返回列表，`local-projects.json` 未改写 |
| `edit-reopened` | 对话框 | 3.08% | 3.24% | 20.76% | 取消后重开，草稿已丢弃且仍显示原目录 |
| `edit-saved-closed` | 对话框 | 1.24% | 0.26% | — | 保存并关闭弹窗后的列表态（原版取 `e1-source-save-result.png`） |
| `edit-saved-reopened` | 对话框 | 3.11% | 3.26% | 20.84% | 保存后重开弹窗，已持久化新目录回填（`revision=2`） |
| `double-click-composer` | 导航 | 5.11% | 5.35% | — | 双击项目行进入预选该项目的聊天输入框（未发送消息） |

### 未配对状态清单

- **原版独有（9 项，见 `report.json` → `unpairedOriginal`）**：`edit-name-entered`（改名草稿）、`edit-saved`（保存中按钮 spinner，Harness 本地写盘同步完成）、`remove-confirmation` / `remove-canceled`（移除确认框 420×158px）、`e1-source-selected` / `e1-source-primary-before-save` / `e1-source-trust` / `e1-source-trust-canceled`（多源目录列表、设为主要及「信任此文件夹吗？」二级确认框）、`original-restored`（探索后恢复原项目名收尾态）。
- **Harness 独有（13 项，见 `report.json` → `unpairedHarness`）**：空态新建草稿/取消/重开（`create-empty-name` / `create-empty-canceled` / `create-empty-reopened`）、绝对路径输入与无效目录校验失败（`create-invalid-input` / `create-validation-error` / `create-valid-input`、`edit-path-entered` / `edit-validation-error` / `edit-valid-input`）、独立详情页 `LocalProjectDetailPage`（`project-detail`）、行菜单进入聊天页（`menu-composer`）、重启桌面进程恢复持久化校验（`relaunch-list`）以及恢复原目录收尾态（`harness-restored`，`revision=3`）。

### 整窗验收暴露的关键缺陷与视觉差距

1. **Shell 内容区限宽把整个项目页从 `1344px` 截断到 `640px`（高优先级）**：[PageShellSpec.kt:83-86](../../apps/shared/src/im/hikaru/harness/client/shell/PageShellSpec.kt:83) 中 `PageId.Projects` 与 `PageId.Project` 返回 `PageShellSpec.NoNavigator`（`ownContentColumn = false`），导致 App Shell 用 `ContentMaxWidth` 包裹了 `LocalProjectsPage`。单独组件测试 `ProjectsRowReplicaDumpTest` 不经过 Shell，测出 `1344px`；但在实跑整窗中整个列表、搜索栏、项目行与行尾菜单整体向内收缩至 `x=984..1624`（宽 `640px`），成为所有列表与菜单截图的首要位置偏差。
2. **创建项目校验失败会清空用户已填草稿（高优先级）**：实测在「登记本机项目」填入名称与不存在目录并点击「保存」时，页面显示红色报错「目录不存在；请重新选择已有目录。」，但两个输入框同时被清空且「保存」变灰。根因在 [LocalProjectsPage.kt:657-659](../../apps/shared/src/im/hikaru/harness/client/page/LocalProjectsPage.kt:657)：`name` 与 `directory` 使用 `remember(state.binding, project?.id, pending?.requestId)`，提交失败时 `state.pendingCreate` 从临时请求回退为 `null` 触发重新初始化。相对地，更换目录模式因 `pending` 恒为 `null`，校验失败后能正确保留输入路径。
3. **搜索键入触发整页切换淡入淡出残影（中优先级）**：[HarnessApp.kt:1534](../../apps/shared/src/im/hikaru/harness/client/app/HarnessApp.kt:1534) 在 `onQueryChange` 中每次按键都将 `navigation.currentPage` 替换为新的 `PageId.Projects(query)`，触发页面级过渡动画，在 `search-no-results` 截图中可直接看到上一帧项目行残影叠在「没有项目」后方。
4. **对话框视觉样式与外壳入口差异（中优先级，含契约边界）**：
   - 新建对话框弹窗区差异 9.38%–9.51%：原版为 `520 × 327px`、圆角 `20px`、大标题「创建项目」+ 右上角 `×`、带文件夹图标前缀的名称框、独立虚线/卡片式「源文件夹 / 在此电脑上添加文件夹」区域、右下角「取消 + 白色胶囊『创建项目』」；Harness 复用了通用 `HarnessDialog`（实测约 `548 × 255px`），无 `×` 按钮，标题为小字「登记本机项目」，源文件夹为绝对路径文本框，底部按钮左对齐为蓝色「保存」+「关闭」。
   - 编辑对话框弹窗区差异 20.76%–20.84%：原版 `520 × 356.56px` 含改名、多源列表、设为主要与移除本地项目；Harness 受单目录契约所限，仅呈现约 `548 × 200px` 的「更换项目目录」。
   - 外壳与导航差异：原版左 Rail 直接提供「项目」入口，Harness 需从 `...` 更多菜单进入且多出顶部前进/后退栏；双击项目行进入聊天页时（差异 5.11%），原版标题显示项目名且输入框停靠底部，Harness 标题显示「KMP Harness」且输入框居中。

## HARNESS-91 / 92 · 整窗与弹窗缺陷修复复验 · 2026-12-06

### 本轮修复项

1. **解除项目页整窗 Shell 限宽**：在 [PageShellSpec.kt](../../apps/shared/src/im/hikaru/harness/client/shell/PageShellSpec.kt) 将 `PageId.Projects` 与 `PageId.Project` 改为 `PageShellSpec(NavigatorKind.None, ownContentColumn = true, docksComposer = false)`（保持 `PageId.Library` 仍使用 `PageShellSpec.NoNavigator`），并同步更新 [PageShellSpecTest.kt](../../apps/shared/test/im/hikaru/harness/client/shell/PageShellSpecTest.kt)。宽窗下 `LocalProjectsPage` 恢复 `max = 1440dp` 居中与 `48dp` 左右边距（内容宽 `1344px`），窄窗（`< 680dp`）保持 `16dp` 边距和标题栏换行可操作；同时在 [LocalProjectsPage.kt](../../apps/shared/src/im/hikaru/harness/client/page/LocalProjectsPage.kt) 补齐列头 40dp 底部细分割线，将行尾操作按钮统一为 `32dp` 常显、展开箭头在悬停/焦点/展开/窄窗下显隐，与原版 `list-default.json` 和 `list-default.png` 对齐。
2. **修复新建校验失败丢草稿并清理陈旧错误**：在 [LocalProjectsPage.kt](../../apps/shared/src/im/hikaru/harness/client/page/LocalProjectsPage.kt) 将 `LocalProjectEditorDialog` 的 `name` / `directory` 草稿及 `active` 隔离键改为 `remember(state.binding, project?.id)`，仅在 `pending != null` 时通过 `LaunchedEffect` 回填待确认创建内容；决定性校验失败使 `pendingCreate` 回退为 `null` 时不再重置草稿，用户可直接修改路径重提；取消/关闭后组件离场、重开清空草稿；更换 `state.binding` 或 `project?.id` 时重置对应草稿，并保留待确认创建复用原 `requestId`、忙时禁用重复提交与绑定隔离语义。在 [LocalProjectsController.kt](../../apps/shared/src/im/hikaru/harness/client/projects/LocalProjectsController.kt) 新增 `clearMutationFailure()`（仅在无进行中变更且无 `pendingCreate` 时清除），由 [HarnessApp.kt](../../apps/shared/src/im/hikaru/harness/client/app/HarnessApp.kt) 在弹窗打开/关闭时调用，避免取消后重开残留上次校验报错。
3. **消除搜索切页残影**：在 [HarnessApp.kt](../../apps/shared/src/im/hikaru/harness/client/app/HarnessApp.kt) 为项目页引入独立 `projectsQuery` 状态（`LaunchedEffect(page)` 仅在导航进入 `PageId.Projects` 时同步初始 `page.query`），搜索输入不再改写 `navigation.currentPage` 的 `PageId.Projects(query)`，避免触发 `NavDisplay` 整页过渡与组件重建；跨页导航（列表 ↔ 详情 ↔ 主页/会话）保留原有过渡。
4. **统一新建与更换目录弹窗结构**：按原版 `create-open.json` / `edit-open.json` 的测量尺寸（宽 `520dp`、圆角 `20dp`、内边距 `20dp`、右上角 `16dp` 偏移的 `24dp` 关闭 `×` 按钮、带文件夹图标前缀的 `40dp` 名称输入/只读展示框、`16dp` 分组间距、圆角 `12dp` 的「源文件夹」卡片、右对齐 `32dp` 的「取消」与主动作按钮）在 Harness 视觉体系内重构 `LocalProjectEditorDialog`。新建打开自动聚焦名称框，更换目录打开自动聚焦绝对路径框，保留 Harness 单目录绝对路径输入与真实目录校验。

### 定向自动化测试与组件复验

- `shared` JVM 测试 **27/27 通过**：`PageShellSpecTest`（9）、`PageNavigatorMatrixAuditTest`（7）、`LocalProjectsControllerTest`（10）、`ProjectsRowReplicaDumpTest`（1）。
- `jvm-app` 桌面交互与截图测试 **29/29 通过**：`LocalProjectsInteractionTest`（7，新增生产 Shell `2560×1214` 1344px 宽度及 `600×800` 窄窗可操作性、新建校验失败保草稿/取消清空/修正保存及更换目录保存重开、搜索不改页面身份且保持焦点/排序/展开状态 3 项回归）、`ProjectsRecentInteractionTest`（19，新增绑定与目标项目切换重置草稿及失败保留草稿回归）、`ProjectsRecentScreenshotTest`（3）。
- 组件级项目行复跑（`ProjectsRowReplicaDumpTest` + `verify-components.mjs`）：产物在 [report.json](../../build/projects-row-post-fix.9r0fpA/report-row/report.json)，几何检查 `default/hover` 的 `root`（`1344×71`）、`row`（`1344×70`）、`nameGroup.h/x/y`（`28/0/21`）全部通过；像素差比率为 `default 1.11%`、`hover 1.09%`（原 `1.11% / 1.15%`）。组件导出不替代下方整窗实跑验收。

### 实跑整窗重采与前后对比

- **运行环境与高度说明**：使用独立数据目录 `--home /tmp/harness-projects-postfix-home.AOAgQ1` 与专用空目录，以 `./kotlin run -m jvm-app --no-compose-hot-reload -- --home <独立目录> --window-size 2560x1214 --theme dark` 启动真实桌面进程（0 次聊天发送，采后已停止进程并清理 `/tmp` 专用目录），通过进程内 `SkiaLayer.screenshot()` 合成完整窗口（含弹窗与菜单）。当前主屏逻辑分辨率为 `2304 × 1296`，受 macOS 菜单栏与 Dock `visibleFrame` 限制，实跑窗口内容区高度被系统钳制为 `1179px`（宽度为精确 `2560px`、DPR `1`）；`2560 × 1214` 满高下的生产 Shell 宽度与布局已同时由 `LocalProjectsInteractionTest` 校验。
- **重采证据与报告**：全部 21 组配对实际图、差分图及 SHA-256 位于本机忽略目录 [projects-window-postfix-2026-12-06.dO2ZNG](../../build/replica/projects-window-postfix-2026-12-06.dO2ZNG/)，离线报告为 [report.json](../../build/replica/projects-window-postfix-2026-12-06.dO2ZNG/report/report.json)（`Pixelmatch threshold: 0.1`，`report-only`；整窗/内容区按重叠顶部 `2560 × 1179` / `[60, 40, 2500, 1139]` 对比，弹窗同时给出固定坐标 `[880, 350, 800, 520]` 与垂直居中对齐 `-18px` 两组裁剪差分）。

#### 关键几何变化（实测非背景像素包络）

| 部位 | 原版基准 | 修复前实跑 | 修复后实跑 |
| --- | --- | --- | --- |
| `list-default` 列表与行 | `x=629, y=64, w=1344, h=154` | `x=984, w=640`（被 Shell 限宽） | `x=632, y=61, w=1344, h=152` |
| `search-no-results` | `x=629, y=64, w=1344, h=139` | 限宽 `640px` 且含上一帧行残影 | `x=632, y=61, w=1344, h=136`（无残影，排序箭头保留） |
| `create-open` 弹窗 | `x=1019, y=443, w=522, h=328` | 约 `548 × 255`（无 `×`，左对齐按钮） | `x=1020, y=442, w=520, h=294` |
| `edit-open` / `edit-saved-reopened` 弹窗 | `x=1019, y=428, w=522, h=358` | 约 `548 × 200`（无名称行与 `×`） | `x=1020, y=442, w=520, h=294` |

#### 配对状态前后差分汇总（21 组，Pixelmatch `threshold: 0.1`）

| 状态 | 类别 | 整窗（前 → 后） | 内容区（前 → 后） | 弹窗区固定 / 居中（前） | 实跑核验要点 |
| --- | --- | --- | --- | --- | --- |
| `list-empty` | 列表 | 1.21% → 1.30% | 0.23% → 0.32% | — | 标题恢复至 `x=632`；轻微上升因 1179px 高度使居中「新建项目」上移 ~18px |
| `create-empty-open` | 对话框 | 1.38% → 0.97% | 1.43% → 1.00% | 6.10% / 6.08%（9.39%） | 520px 弹窗，名称自动聚焦；实跑验证无效路径报错保草稿、取消重开清空及修正提交成功 |
| `list-default` | 列表 | 0.27% → 0.21% | 0.25% → 0.19% | — | 精确 `1344px` 宽，列头底线与行尾常显按钮到位 |
| `list-hover` | 列表 | 0.37% → 0.43% | 0.36% → 0.42% | — | 1344px 整行悬停底色与展开箭头生效（原版悬停卡片向左多扩 12px 形成细微背景差） |
| `list-expanded` | 列表 | 0.39% → 0.22% | 0.38% → 0.20% | — | 单击展开「暂无聊天」，`1344px` 对齐 |
| `sort-name` | 列表 | 0.28% → 0.22% | 0.27% → 0.20% | — | 名称排序箭头切换且在后续搜索后保持 |
| `search-match` | 列表 | 0.28% → 0.22% | 0.27% → 0.20% | — | 名称搜索命中单行，无切页动画 |
| `search-directory` | 列表 | 0.26% → 0.20% | 0.25% → 0.19% | — | 目录片段 `sxQtSaSI` 命中单行 |
| `search-no-results` | 列表 | 0.24% → 0.17% | 0.22% → 0.15% | — | 居中「没有项目」，彻底无上一帧行残影 |
| `search-cleared` | 列表 | 0.28% → 0.22% | 0.27% → 0.20% | — | 清空搜索恢复列表，排序状态保留 |
| `row-menu` | 菜单 | 0.40% → 0.32% | 0.40% → 0.31% | — | 菜单锚点对齐 `1344px` 行尾 `···` |
| `create-open` | 对话框 | 1.55% → 1.11% | 1.62% → 1.15% | 6.10% / 6.08%（9.38%） | 弹窗裁剪区差异降幅约 35%，名称聚焦 |
| `create-name-entered` | 对话框 | 1.57% → 1.12% | 1.64% → 1.16% | 6.19% / 6.14%（9.51%） | 输入 `Harness Window Audit Fixture` |
| `create-canceled` | 对话框 | 0.26% → 0.20% | 0.25% → 0.19% | — | 取消关闭，未写入新项目 |
| `create-reopened` | 对话框 | 1.55% → 1.11% | 1.62% → 1.15% | 6.10% / 6.08%（9.38%） | 重开清空草稿并聚焦名称；验证右上角 `×` 可关闭 |
| `edit-open` | 对话框 | 3.09% → 1.61% | 3.25% → 1.68% | 9.65% / 10.07%（20.76%） | 弹窗裁剪区差异减半以上，只读名称 + 自动聚焦路径框 |
| `edit-canceled` | 对话框 | 0.28% → 0.22% | 0.26% → 0.20% | — | 取消后 `local-projects.json` 仍为 `revision=1` 原目录 |
| `edit-reopened` | 对话框 | 3.08% → 1.60% | 3.24% → 1.67% | 9.64% / 10.07%（20.76%） | 重开回填原目录；另已实跑无效路径报错保草稿 |
| `edit-saved-closed` | 对话框 | 1.24% → 1.18% | 0.26% → 0.19% | — | 修正为替换目录保存关闭，`local-projects.json` 更新至 `revision=2` |
| `edit-saved-reopened` | 对话框 | 3.11% → 1.62% | 3.26% → 1.69% | 9.67% / 10.09%（20.84%） | 重开准确回填已持久化新目录，差异较修复前降幅 >53% |
| `double-click-composer` | 导航 | 5.11% → 4.82% | 5.35% → 5.05% | — | 双击行进入主页并预选 `Harness E1 Synthetic Project` |

### 仍存在的差异与环境限制

- **契约与产品边界差异（按要求保留）**：Harness 沿用单目录契约，不提供改名、多源目录、设为主要、信任弹窗、移除项目、置顶和更新时间列；列表工具栏保留 Harness 刷新按钮；新建按钮在路径非空前保持禁用。
- **未在本轮范围的外壳差异**：左 Rail 项目入口仍在「更多」菜单；双击行进入聊天页的标题与输入框居中布局未改动。
- **环境与基准限制**：本轮实跑受当前主屏 `2304 × 1296` 的 macOS `visibleFrame` 限制，窗口高度为 `1179px`（宽度为精确 `2560px`），与原版 `1214px` 相差 `35px`；此外窄窗、浅色、键盘 Tab 焦点与多行排序仍缺少原版配对基准（`P-E1-14` 待后续 E2 补采）。

## HARNESS-91 / 92 · 对齐 Codex 项目契约与源文件夹结构 · 2026-12-06

按用户确认将本机项目契约与对话框结构完整对齐原版 Codex：

1. **移除绝对路径输入框与多余提示文案**：[LocalProjectsPage.kt](../../apps/shared/src/im/hikaru/harness/client/page/LocalProjectsPage.kt) 的 `LocalProjectEditorDialog` 不再提供绝对路径文本输入或多余辅助提示，空源文件夹区域完全对齐原版圆角 `12dp` 容器、居中「在此电脑上添加文件夹 ⌄」设备菜单与 `FolderAdd` 图标「添加」胶囊按钮；桌面端通过 [DesktopLocalProjectDirectoryPicker.kt](../../apps/jvm-app/src/im/hikaru/harness/desktop/projects/DesktopLocalProjectDirectoryPicker.kt) 调起系统原生目录选择器（macOS `FileDialog` `apple.awt.fileDialogForDirectories`，支持多选），新建按钮在至少选择一个有效源文件夹且名称非空前保持禁用。
2. **数据契约与持久层对齐 Codex**：在 [LocalProjectModels.kt](../../apps/shared/src/im/hikaru/harness/client/projects/LocalProjectModels.kt)、[LocalProjectRepository.kt](../../apps/shared/src/im/hikaru/harness/client/projects/LocalProjectRepository.kt)、[LocalProjectsController.kt](../../apps/shared/src/im/hikaru/harness/client/projects/LocalProjectsController.kt)、[DesktopLocalProjectStore.kt](../../apps/jvm-app/src/im/hikaru/harness/desktop/projects/DesktopLocalProjectStore.kt) 和 [DesktopLocalProjectRepository.kt](../../apps/jvm-app/src/im/hikaru/harness/desktop/projects/DesktopLocalProjectRepository.kt) 补齐：
   - **改名与多源目录 / 设为主要**：`LocalProject.roots` 支持多个去重规范目录（`roots.first()` 为主要目录 `primaryRoot`，作为新会话 `cwd` 与文件搜索根），支持在编辑弹窗中改名、增删源文件夹以及悬停/聚焦非主行点击「设为主要」提升至首位；
   - **信任弹窗与信任持久化**：`LocalProjectSnapshot.trustedDirectories` 持久化已信任目录；新建或编辑提交包含未信任目录时弹出 `400dp` 圆角 `16dp` 的 `LocalProjectTrustDialog`（「信任此文件夹吗？」），仅列出本次新增未信任目录；取消保留编辑草稿，点击「信任文件夹」后原子落盘；
   - **移除项目**：行菜单「移除项目」与编辑弹窗左下角「移除本地项目」均弹出 `420dp` 圆角 `20dp` 的 `LocalProjectRemoveDialog`（「移除 `<name>`？」），确认后仅移除应用登记与项目会话关联，不删除磁盘文件与已有会话，并保留持久创建回执；
   - **置顶与更新时间列**：新增 `pinned` 与 `updatedAtEpochMillis` 字段；列表采用与原版一致的 `1120px / 64px / 128px`（`gap 16px`）三列网格，默认按「更新时间 ↓」排序且置顶项始终优先；行尾含 `···`（独立 `160dp` 右对齐 `16dp` 圆角 5 项菜单：新聊天、置顶/取消置顶、编辑项目、归档聊天、移除项目）、置顶按钮与新聊天按钮；工具栏移除原版没有的「刷新项目」按钮（仅保留搜索框与「创建」，读取失败状态栏仍保留「重试」）；设备下拉菜单对齐原版「此电脑 ✓ / 远程设备 / 未连接任何远程主机 / + 添加远程主机」。
3. **验证结果**：
   - **组件级项目行离线比较首次全部 `PASS`**：[report.json](../../build/projects-row-codex-aligned.UzkjWE/report-row/report.json) 中 `default` 与 `hover` 全部 20 项几何检查（`root 1344×71`、`row 1344×70`、`nameGroup 1120×28 @ (0,21)`）误差 `0px` 全部通过，像素差比率 `default 1.22%` / `hover 1.19%`。
   - **实跑桌面窗口截图核验**：独立 `--home` 实跑采集并逐张目视检查 [projects-codex-aligned-2026-12-06.QO0ANT](../../build/replica/projects-codex-aligned-2026-12-06.QO0ANT/actual/) 中的 `list-empty`、`list-default`、`list-pinned`、`row-menu`、`create-open-polished`、`edit-open-dual`、`edit-hover-second`、`remove-confirmation`（并当场修正了源文件夹行悬停背景色透明度覆盖问题）；临时进程与 `/tmp` 目录已清理。
   - **自动化测试**：`shared` JVM 测试（`PageShellSpecTest`、`LocalProjectsControllerTest` 等）与 `jvm-app` 桌面项目测试（`DesktopLocalProjectStoreTest`、`DesktopLocalProjectRepositoryTest`、`DesktopProjectFileSearchTest`、`LocalProjectsInteractionTest`、`ProjectsRecentInteractionTest`、`ProjectsRecentScreenshotTest`）全量回归中覆盖新建禁用门控、选择器添加、信任弹窗取消/确认、校验失败保草稿、改名、多源与设为主要、置顶排序、移除确认与磁盘安全。
   - **细节二轮对齐（菜单 / 悬停 / 状态态）**：
     - 同步原版 Codex 的设备下拉菜单（`ProjectDeviceSelector`）、行 `···` 操作菜单（`ProjectRowActionMenu`）、移除顶部多余刷新按钮、行悬停 `-12dp` 左右外扩与相邻分割线隐藏（同时将行 `combinedClickable` 改为透明 `ripple(color = Color.Transparent)`，修复此前 `indication = null` 导致单击展开在测试时钟下未触发的回归）。
     - 移除 `LocalProjectStatus` 自有红框/警告图标横幅样式，按 Codex `webview.asar`（`4948.f0c7a81748.js` / `400187.2ef54b8a93.js` / `zh-CN` 词条）对齐：加载态在列头下方渲染 4 行 `70dp` 骨架屏（`ProjectsLoadingSkeleton`）；读取失败态在列头下方渲染无边框居中块（`无法加载项目` `18sp` Medium + 次要说明 + 居中胶囊 `重试` 按钮 `bg-text/5`、`rounded-full`）。
     - 按 Codex `webview.asar`（`4948.f0c7a81748.js`、`638731.3dd48c9468.js`、`13835.664a2e16a5.js`）对齐三处列表头部与行内控件：项目行展开图标改为 `ProjectExpandToggle`（`ghostMuted` + `size="inline"`，无悬停背景方块，悬停仅图标由次要色提亮为主色）；表头 `名称`/`更新时间` 改为 `ProjectSortHeaderButton`（无悬停背景块，悬停仅文字与箭头变主色，排序图标改为 Codex `arrow-up-md-light-16` 16px 竖箭头 `HarnessIconName.ArrowUp`）；顶部搜索栏改为 `ProjectToolbarSearchField`（对齐 `toolbar-compact`：透明底、`1dp` 描边、`RoundedCornerShape(50)` 胶囊、`240×32dp`）。
     - 回归验证：`./kotlin test -m jvm-app --include-classes="*ProjectsRecentInteractionTest" --include-classes="*LocalProjectsInteractionTest" --include-classes="*ProjectsRecentScreenshotTest"` **30/30 通过**（含新增 `loadingSkeletonAndErrorStatusFollowCodexLayoutUnderColumnHeader`），并逐项目视对比 `ProjectsReady-1440x900-{dark,light}.png`、`ProjectsError-1440x900-{light,dark}.png` 与 `ProjectsLoading-1440x900-light.png`。

