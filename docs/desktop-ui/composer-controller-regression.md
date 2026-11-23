# Composer controller 两项失败排查（2026-11-21）

结论：两项失败来自测试的等待方式。业务断言仍有效；附件材料化引入真实 `Dispatchers.Default` 调度之后，`runCurrent()` 不再代表提交已进入创建／本地完成等待。此次只修正两项测试的同步点，未修改 controller、附件实现、已收口菜单或编译配置。

## 复现与运行时证据

首次 P0 在 controller 阶段 4/6 通过后停止，第二轮未启动，见 [原始报告](../../build/replica/composer-cycle-p0-20261121/report.md)。随后用 `./kotlin test -m shared -p jvm` 和两项独立 `--include-test` 选择器复现，通过 JDWP 附加 IDEA 调试器，在原失败断言前暂停。

| 测试及原行号 | 断点直接读取的状态 | 含义 |
| --- | --- | --- |
| `editsDuringCreateAndLocalCompletionArePreserved`，785 | `create` 已完成；`send` 活跃；`createCalls=0`、`awaitIdleCalls=0`；`action=Creating`、`runState=Unknown`、`lastAcceptedReceipt=null`；草稿为 `during create` | 测试自行释放了 create gate，但实际连 `create()` 都尚未进入；此时断言 `WaitingForLocalIdle` 过早 |
| `stopAcknowledgementReleasesLocalWaitAndTheHostSettlesIdle`，885 | `idle` 和 `send` 活跃；`awaitIdleCalls=0`；`action=Sending`、`runState=Unknown`、`lastAcceptedReceipt=null`；选中 `session-a`，草稿为 `run` | 请求尚未被接收，停止尚不可用，`cancel()` 返回 null 符合当时状态 |

两处 `attachments=[]`、`attachmentError=null`。`materializeComposerAttachments()` 即使接收到空列表仍进入 `withContext(Dispatchers.Default)`；测试调度器的 `runCurrent()` 不能等待外部线程池以及随后回到测试调度器的 continuation。附件能力在 `87f15c2c` 引入，比这两项原测试晚。

最初的 logpoint 表达式受 IDE 类路径影响，提示无法访问 `java.io.Serializable`，未据此推断值；改为暂停后直接读取对象字段获得上述证据。部分集合 renderer 同样不可用，表中仅记录可读取的字段。调试后的 CLI 仍报告 0/2 通过、2 项失败；调试等待会拉长耗时，不用于性能结论。本次创建的两个断点已移除，调试进程已结束，原有三个禁用断点保留。

## 修复

在 `ConversationControllerTest.kt` 增加测试内 `CompletableDeferred<Unit>` 阶段信号：

- 草稿测试等待实际进入 `createResult` 后才执行“创建中编辑”，释放创建后再等待实际进入 `idleResult`，随后断言状态并执行“完成等待中编辑”。
- 停止测试等待进入 `idleResult`，确认 `WaitingForLocalIdle` 与 `canCancel` 后调用停止，保留取消发送协程、保留回执和恢复 Idle 的断言，另检查取消目标恰为当前会话且只进入一次本地等待。

信号在假操作到达对应阶段时完成，原 gate 保持挂起，确保检查发生在指定阶段。未使用 sleep、重试、放宽状态预期或增大超时。若实现无法到达阶段，测试仍会失败。

## 验证与证据

定向测试：2/2 通过，0 skipped／aborted／failed，JUnit 执行耗时 309 ms（不含编译）。[定向日志](../../build/replica/composer-controller-fix-20261121/focused-after.log)。

两轮 P0 的实际结果记录在 [循环文档](composer-cycle.md) 和 [新报告](../../build/replica/composer-cycle-p0-fixed-20261121/report.md)。每轮仍使用原来的 7 项 UI 和 6 项 controller 选择器，失败即停止；未修改循环脚本。

证据目录：`build/replica/composer-controller-fix-20261121/`。`debug-before.log` 和 `debug-fields.log` 保留修复前复现，`ConversationControllerTest.before.kt` 与 `source-before.json` 保留修改前源码和散列。`unchanged-check.json` 确认既有 6 项已验收源码／配置散列及 229 项输入散列均未变化；本轮记录的 controller、附件实现和循环脚本也未变化。

此次仅验收自动 P0 回归。原版采集、Compose 结果导出、离线比较继续独立，未在本轮启动；真实 IME、完整窗口焦点和真实发送／停止链路仍待验收。
