# T0 原版 CDP 连通性自检

任务：Kaneo **HARNESS-77**（看板由主会话同步）。结论：**PASS，仅限 T0 连通性**。

## 来源与范围

用户压缩包原始清单：`/var/folders/5f/ssbgv_654cg21y7ztd9kljc40000gn/T/kmp-archive-review-qbpfintr/inner/TODO.md` 第 5 行首个未勾选项：

> T0 环境自检：CDP 能连上原 app | verify: node scripts/extract.mjs ping

依据 [工作流](replica-workflow.md) 与 [通用组件说明](replica-components.md)，使用本仓库已适配路径 `scripts/replica/extract.mjs`。任务与进度仍沿用 Kaneo 和本记录，不新建根目录 TODO/PROGRESS 或修改临时解压清单。

本次只确认现有原版 Codex 页面 CDP 可连通。**T1（亮色 tokens 提取并落到 Kotlin Theme）尚未执行**；T2–T5 同样未执行。`ping` 不代表主题、组件像素、状态、交互行为或完整应用验收通过。

## 命令与环境

- 工作目录：`/Volumes/Data/IdeaProjects/kmp-harness`。
- HEAD：`3d0440d0035efd47cd3b71bdcd3ff61b04a894bc`。
- 运行前命令：`node --version`，退出码 `0`，输出 `v24.21.0`。
- 自检命令：`node scripts/replica/extract.mjs ping`。
- 自检退出码：**0**，stderr 为空，无 signal、无超时。
- 开始时间（UTC）：`2026-11-21T16:23:58.463Z`。
- 结束时间（UTC）：`2026-11-21T16:23:58.680Z`。
- `CDP_URL`、`CDP_TARGET` 均未设置，使用默认 `http://127.0.0.1:9222`。
- 外层运行限制 20 秒；连接器请求目标列表、建立连接及单次 CDP 调用各有 5 秒限制。

原始 stdout：

```text
Codex CDP OK {
  theme: 'light',
  width: 2554,
  height: 1317,
  density: 1,
  locale: 'zh-CN'
}
```

主题来自页面根节点 computed `color-scheme`；viewport 是 `innerWidth × innerHeight`，即 **2554 × 1317 CSS px**；density 是 `devicePixelRatio`，即 **1**。这些是运行时环境元数据，不是主题 tokens 或组件样式基准。

## 成功约束

已查阅当前 `scripts/replica/extract.mjs` 的 `connect()` / `run()` / `ping` 路径，成功要求：

1. CDP 地址必须为本机 HTTP（允许 `127.0.0.1`、`localhost`、`[::1]`）。
2. `/json/list` 返回成功 HTTP 响应，仅选择 `type === 'page'` 且 URL **以 `app://-/index.html` 开头**的目标；设置 `CDP_TARGET` 时还须匹配目标 ID。
3. 筛选后必须恰好一个原版页面，WebSocket 必须为 `ws:` 且与 CDP HTTP endpoint 同 host（含端口）。
4. 对该页面执行只读 `Runtime.evaluate`，成功读取主题、viewport、density、locale 后打印 `Codex CDP OK`，并关闭本次客户端连接。

本次退出码 0 与上述 stdout 确认该路径成功；未用 synthetic 页面代替原版，也未为自检改变目标筛选或调试安全约束。因首次成功，未运行额外 `/json/list` 诊断或采集页面列表。

## 原始证据

下列均为 `build/replica/` 下**临时构建产物**，独占新目录 `task-t0-jCvUzD`；清理 build 后不保证保留，长期留存需另外归档。

- [原始 stdout](../../build/replica/task-t0-jCvUzD/ping.stdout.log)
- [原始 stderr（空文件）](../../build/replica/task-t0-jCvUzD/ping.stderr.log)
- [原始退出码](../../build/replica/task-t0-jCvUzD/ping.exitcode.txt)
- [运行元数据、UTC 时间与命令](../../build/replica/task-t0-jCvUzD/run.json)

## 副作用与恢复

仅产生本记录和上述原始证据；本次 CDP 客户端连接已由脚本关闭。不发送测试消息、不读取聊天内容、不截图、不打开菜单、不切换主题、不调整窗口、不改变产品/UI 源码或配置；不重启/退出原应用、不杀进程。没有需要恢复的 UI 或设置变更。未暂存、提交或推送。

范围检查使用 `git diff --check -- docs/desktop-ui/replica-task-t0.md`（退出码 0）；因文档是新文件，另用 `git diff --no-index --check -- /dev/null docs/desktop-ui/replica-task-t0.md` 覆盖未跟踪内容，未报告空白错误（退出码 1 表示新文件存在差异）。
