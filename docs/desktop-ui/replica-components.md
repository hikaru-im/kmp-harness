# 通用组件采集与离线比较

更新：2026-11-21。任务沿用 Kaneo **HARNESS-76**。这是现有菜单工作流的增量工具，不是另一套模板、agent loop 或整窗验收；没有更改产品 UI、菜单像素、构建配置、MCP 配置或依赖。`ping` 只是连接诊断，`tokens` 只是主题数值采集。

## 定位与采集

从仓库根目录运行，Node 22+；依赖沿用 `npm ci --prefix scripts/replica` 的 `pngjs`／`pixelmatch`。CDP 继续只允许本机 HTTP、匹配 `app://-/index.html` 的唯一页面及同主机 WebSocket；多个页面时用 `CDP_TARGET` 精确选择。

```sh
node scripts/replica/extract.mjs find '添加'
node scripts/replica/extract.mjs inspect "$MEASURED_ROOT_SELECTOR" 3
```

`find` 搜索直接文字、aria-label、title、data-testid，最多扫描 10000 节点、返回 50 个；`inspect` 要求唯一根节点，深度 0–8（默认 3），最多 200 节点。截断返回 `truncated: true`。这是定位信息，不是基准；应在原版核对 root/part 的唯一性、范围与真实行为。

新组件使用独立 `replica-selectors/v1`，不改变旧 `selectors.json`。以下命令**必须先填写刚实测的环境变量**；没有内置猜测的原版选择器，也没有占位样本：

```sh
# MEASURED_ROOT_SELECTOR 是原版整个 composer；MEASURED_ADD_SELECTOR 是其内部加号按钮。
# 主题必须与当前页面 computed color-scheme 一致。
: "${MEASURED_ROOT_SELECTOR:?先用 find/inspect 实测原版根选择器}"
: "${MEASURED_ADD_SELECTOR:?先实测根节点内的加号按钮选择器}"
: "${MEASURED_THEME:?填写当前实测 light 或 dark}"
export MEASURED_ROOT_SELECTOR MEASURED_ADD_SELECTOR MEASURED_THEME
node --input-type=module -e '
  import {writeFileSync} from "node:fs";
  const p = process.env;
  writeFileSync("/tmp/composer-components.selectors.json", JSON.stringify({
    schema: "replica-selectors/v1", components: {
      "composer-add": {root: p.MEASURED_ROOT_SELECTOR,
        parts: {addButton: p.MEASURED_ADD_SELECTOR}, target: "addButton",
        states: ["default", "hover", "focus"], theme: p.MEASURED_THEME,
        before: [], after: []}
    }
  }, null, 2), {flag: "wx"});'
node scripts/replica/extract.mjs component \
  /tmp/composer-components.selectors.json composer-add build/replica/component-reference-new
```

### 选择器与状态 schema

- `components.<name>`：安全文件名形式的组件名；`root` 全局唯一，`parts` 是 root 内部的命名选择器（每个必须唯一且可见）。部件名不能是 `root`；1–32 个。`target` 必须是部件名。
- `states`：非空、去重、包含 `default`，仅支持 `default`／`hover`／`focus`。selected、disabled、pressed、focus-visible 等不能靠改名字采集，直接报错。
- `theme`：`light` 或 `dark`，要求 computed color-scheme 精确匹配，不自动切换主题。
- `before`／`after`：最多 20 个动作。支持 `{ "type": "click", "selector": "实测唯一选择器" }`（实际 CDP 鼠标按下／释放）和 `{ "type": "key", "key": "Escape" }`／`Tab`。不接受任意 eval 脚本。动作是否涉及数据／费用仍受项目授权边界约束。
- 每个状态前先 blur 当前焦点并将指针移到 root 外，再驱动状态：hover 用 CDP mouseMoved；focus 用真实 DOM `.focus()` 并核对 activeElement，**不是** CSS 伪类模拟，也不宣称键盘 Tab 顺序或 focus-visible 已验证。记录 `:focus-visible` 的实际值，不将它等同于 focus。
- 状态采集前等待 120ms 是工具稳定窗口，不是原版动画时长测量。若组件仍在过渡，需要独立测量后再采证。每张图要求 root/parts 在 viewport 内、正尺寸、有限几何，state 的 hovered/focused 与目标一致。使用 Chromium `checkVisibility({opacityProperty:true, visibilityProperty:true, contentVisibilityAuto:true})` 检查祖先透明／不可见，再由 IntersectionObserver 计算祖先 overflow 等有效裁剪；完全裁剪拒绝，普通 overflow 容器或部分可见不误拒。旧 Chromium 没有 checkVisibility 时失败关闭。这不是兄弟节点遮挡、透明背景颜色或任意绘制效果的完整可见性分析。
- DOM 几何与鼠标坐标保持 viewport CSS px；截图 clip 使用页面 CSS px，即 rect.x0/y0 加 scrollX/scrollY。证据 `coordinates` 声明这两个坐标空间，`page` 记录 scrollX/scrollY 及文档宽高；viewport 仍记录在 meta.width/height。viewport／主题／DPR／来源及页面滚动／尺寸在状态间不能变化。
- before 中途出错也会先尝试复位再执行全部 after；after 失败同样不发布成功目录。临时目录清理后不留下 `complete` 证据。after 是调用者明确注册的恢复动作，不是自动回滚任意用户操作；采集前必须明确恢复路径。
- 发布先独占创建输出目录，图片逐个 `COPYFILE_EXCL` 复制，`component.json` 最后复制；不再依赖 POSIX rename 替换空目录。复制失败只清理本次成功写入的文件并尝试移除空目录，保留第三方已有／竞争创建文件；Node copyFileSync 负责移除未完成的目标文件。已有输出（包括空目录）一律拒绝。此实现采用 Node 跨平台 API，Windows 未实测。

## 真实 Compose JVM 导出

已注册的 `composer-add` 是真实 `LiveConversationComposer`，736dp 宽、无模型／后端，部件 `addButton` 映射到已有 `live-composer-attachment` tag；不增加产品 tags、不改变样式。测试 wrapper 只定位 root 并观察鼠标事件。默认环境为 light、1000×700 CSS px、density 1。

**没有原版基准也能检验导出器**，但是只能得到 `kind: probe`，离线比较器会拒绝它：

```sh
REPLICA_COMPONENT_ACTUAL="$PWD/build/replica/component-probe-new" \
  ./kotlin test --build-dir "${TMPDIR}kmp-jvm-0141.s80chJ/build" \
  -m shared -p jvm \
  --include-classes=im.hikaru.harness.client.app.ComposerComponentDumpTest
```

配对导出时额外设置 `REPLICA_COMPONENT_BASELINE="$PWD/build/replica/component-reference-new"`；测试从该 `component.json` 读取主题／viewport／density，并记录其 SHA-256，**不读取或复制基准几何和像素**。当前注册要求 `composer-add`、parts=`["addButton"]`、target=`addButton`、states=`["default","hover","focus"]`；宽 800–4096、高 300–4096、density 0.5–4。不匹配报错，不假装通用 fixture 支持所有组件。新增注册应写真实 Compose 测试，不只添加名字。

每个状态前 `FocusManager.clearFocus(force=true)` 与实际 mouse move 到组件外，检查按钮不聚焦；hover 通过真实 `performMouseInput`，观察到的局部指针必须位于按钮内；focus 使用可信 `SemanticsActions.RequestFocus`，同时 `assertIsFocused()` 和读取 `SemanticsProperties.Focused`。不点击加号、不打开文件选择器、不发消息。每次用测试时钟前进 500ms，额外前进后要求截图 SHA 不变；结束复位后截图必须恢复到初始 default SHA。500ms 只是 fixture 稳定预算，不是原版动画 spec。`focusVisible: null` 表示 Compose 此测试不宣称 CSS 等价状态。

所有图片先写临时目录，所有断言与清理成功后才发布 manifest。未传输出路径时，测试仍真正运行并写 `/tmp/composer-component-probe-*/actual`，不是静默跳过。传入的输出目录必须新建；不能与基准重叠。

## 证据与离线验收

`component.json` 使用 `schema: replica-component/v1`：

- `kind` 为 reference／actual／probe，`complete: true`，`component`、`capturedAt`；`contract` 指定 parts／target／states。
- `meta` 包含 theme、width、height（CSS px）与 density（CDP DPR 或 Compose 实际 LocalDensity）。`source` 分别记录 CDP URL／target ID／user agent／平台，或 Compose test class／OS／Java 版本／fixture 范围。
- `states.<state>` 包含 root.rect 与 parts.<name>.rect（x0/y0/w/h，CSS px）、interaction 驱动与观测、image 相对文件名及 imageSha256。CDP 另存计算样式。actual 必须有准确 `referenceSha256`。

```sh
# 默认：几何与证据严格检查，跨应用像素只报告，不据此判 PASS/DIFF。
node scripts/replica/verify-components.mjs \
  build/replica/component-reference-new build/replica/component-actual-new \
  build/replica/component-report-new
# 严格像素：需另一个尚不存在的报告目录。
node scripts/replica/verify-components.mjs \
  build/replica/component-reference-new build/replica/component-actual-new \
  build/replica/component-report-strict-new --strict-pixel 0.08
```

退出码 0=所选检查 PASS；1=DIFF；2=用法／证据错误。默认 PASS **不等于像素通过**。strict 要求每状态差异率不超阈值；尺寸／density 不同必为 DIFF。两种模式均要求依赖齐全、PNG 可解码、图片 SHA 正确且与几何／density 一致。缺图片、空状态、缺部件、NaN/null 几何、错误主题／窗口／来源／baseline SHA、不匹配 contract、probe 冒充实际均拒绝通过。不接受图片路径逃逸／符号链接逃逸；不覆盖基准、实际图片或旧报告，报告必须独立新目录。

几何比较 root 尺寸及部件相对 root 的位置和尺寸，容差固定 1 CSS px；**不比较绝对窗口位置**。report.json／report.md 明确 pixelMode 以及整窗、键盘顺序、业务行为仍待验收。没有源码颜色字面量匹配，也没有 CDP ping 行为验收。cycle 的既有套件和有限轮数不变；当前没有真实原版注册基准，不将该新入口硬塞进已有菜单 suite。

## 行为观察清单与缺证据处理

对每个后续原版组件记录：版本／URL／目标、主题与 viewport/DPR、初始条件、真实触发方式、前后可见状态、是否仅 hover 或实际激活、键盘焦点与 focus-visible、菜单关闭／重开、动画时长／缓动（未测写待验证）、副作用与 after 恢复结果。对应 Compose 再采集，不依据模板、源码常量或 mock 结果造原版 spec。

本轮只证明工具和真实 JVM 状态导出可运行。原版 composer/addButton 的选择器、基准、两端像素比较、完整应用窗口、dark/DPR≠1 实机与 Tab 顺序尚未采验；保留待采，不把 mock CDP 或 probe 当原版样本。

## 本轮验证索引（2026-11-21）

从仓库根执行：

```sh
node --test scripts/replica/components.test.mjs scripts/replica/legacy.test.mjs scripts/replica/cycle.test.mjs
REPLICA_COMPONENT_ACTUAL=/tmp/replica-components-jvm-probe-20261121-stable \
  ./kotlin test --build-dir /var/folders/5f/ssbgv_654cg21y7ztd9kljc40000gn/T/kmp-jvm-0141.s80chJ/build \
  -m shared -p jvm --include-classes=im.hikaru.harness.client.app.ComposerComponentDumpTest
```

- Node：审查修复及部件别名回归后 **57/57** 通过（组件采集／比较／发布 39、旧 CLI／菜单保护 8、bounded cycle 10）；日志 `/tmp/replica-components-node-20261121-alias-final.log`。负例涵盖失败后 after、无残留成功目录、状态顺序隔离、focus 拒绝、错主题、非法图片、空状态／部件、来源／窗口／散列错配、严格像素与尺寸／密度、缺依赖和原有入口兼容。新增滚动坐标、祖先不可见／完全裁剪及真实文件系统发布成功／中途失败／最终 manifest 失败／已有目标／第三方竞争文件保护测试（I/O 错误为显式故障注入）。
- JVM：1/1 通过，0 skipped；日志 `/tmp/replica-components-jvm-20261121-stable.log`。实测输出 `/tmp/replica-components-jvm-probe-20261121-stable/component.json` 及 `composer-add.default.png`、`composer-add.hover.png`、`composer-add.focus.png`。manifest 的 hover=true/focused=false、focus=false/true 分别经输入与语义断言；三张图不同，复位后恢复 default，非修改产品状态或复制基准。
- 构建使用现有临时 Amper build-dir，未全量 clean；审查修复未改 Kotlin，因此未重复编译。原版未采集，无原版像素 PASS 声明。以上 `/tmp` 与 `/var/folders/.../T` 文件会被系统清理；本节保留可重跑命令、范围与结果，长期证据应另存这些产物。

### 审查修复的真实本地 CDP 回归

新增 `scripts/replica/components.browser.mjs` 是可重跑的隔离页面回归，不连接 Codex／用户页面。先按 ego-browser skill 读取本机指南，然后运行：

```sh
ego-browser skill
ego-browser nodejs -e 'const task = await taskSpace("component capture regression fixtures"); console.log({spaceId:task.spaceId});'
# 将下面 taskSpace 的编号替换为上一条实际返回值；输出目录必须是新路径。
ego-browser nodejs -e 'const task = await taskSpace(4); const {runBrowserRegression} = await import("file:///Volumes/Data/IdeaProjects/kmp-harness/scripts/replica/components.browser.mjs"); console.log(await runBrowserRegression(task.page("p1"), "/tmp/replica-components-real-cdp-20261121-alias-final"));'
# 核对结果后另一次调用关闭临时浏览器，不保留页面。
ego-browser nodejs -e 'const task = await taskSpace(4); await task.finish({keep:[]});'
```

实际 macOS／Chromium 156／DPR 1 执行 **6/6 通过**：

1. 页面 top=800、scrollY=400 的 100×60 红块，几何 y0=400，实际 PNG 100×60，解码采样 `[255,0,0,255]`，已打开确认整块红色，不再截到白背景。
2. 正常 overflow:hidden 祖先仍可采集。
3. 祖先部分裁剪仍可采集，不因存在 overflow 一律误拒。
4. 祖先 opacity:0 即使节点自身 opacity 为默认 1 也拒绝；不发布目录。
5. 祖先完全裁剪拒绝；不发布目录，无临时采集目录残留。
6. `parts:{button:'#button',action:'#component button'}` 映射同一 DOM 节点时可正常采集；仅对可见性观察目标去重，两个部件别名与各自测量均保留，不再等待不存在的额外 IntersectionObserver 目标。

日志 `/tmp/replica-components-real-cdp-20261121-alias-final.log`；结构化结果 `/tmp/replica-components-real-cdp-20261121-alias-final/results.json`；滚动红块图片 `/tmp/replica-components-real-cdp-20261121-alias-final/scrolled-red/fixture-red.default.png`。另有 visible-overflow-parent／partially-clipped 的图片与 manifest。均为 data: 本地合成页面，来源校验不允许拿它们做原版验收。临时浏览器已关闭。Windows 发布行为与其他 Chromium 版本未实测，不宣称跨平台实机验证完成。
