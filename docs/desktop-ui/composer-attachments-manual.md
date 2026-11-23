# 完整应用附件手动验收（2026-11-21）

当前状态：**手动验收完成，有待处理项**。后续已通过 Compose MCP、现有 JVM 指针工具及按 PID 操作的原生输入恢复控制，完成取消、文本选择、移除、大小／数量超限与草稿保留验证。单次选 9 个静默截断、提示可发现性和多附件显示溢出已记录，未改界面。下文先保留首次阻塞历史，随后列出恢复后的实测结果。

实现更新（2026-11-23）：Composer 附件数量没有固定上限；发送前共享材料化会限制累计文件字节数、文本字符数及元数据／提示词包装开销，单文件大小与文本长度限制仍保留。超出累计预算会阻止发送并保留草稿和附件。本文件中 2026-11-21 的数量限制截图和行为记录属于改动前历史，不代表当前实现。

## 已完成的准备

使用现有 `./kotlin`、既有 APFS 构建缓存，以 `--no-compose-hot-reload` 启动完整 `jvm-app`，窗口 1000×680、浅色；未开启循环或源码监听。临时 home 隔离设置和会话，测试模型端点为 `http://127.0.0.1:9/v1`。运行时 PID 19961，窗口 ID 6294。实际截图可见完整欢迎页、加号和 Attachment Test Model。

准备了 `sample.txt`（UTF-8 文本）、`oversize.txt`（524289 字节，超过 512 KiB）和 `count/` 内 9 个小文件。具体本机路径见 [fixture.json](../../build/replica/composer-attachments-manual-20261121/fixture.json)。没有向真实模型发送请求。

## 阻塞与证据边界

原生控制工具能列出 `MainKt`／`com.jetbrains.jbr.java`，但按名称、bundle ID、Java 程序路径连接均失败；临时应用路径尝试也超时。系统输入尝试未在截图中产生草稿或打开加号菜单，不能作为动作成功的证据。临时应用登记已撤销，测试 JVM 已终止（启动进程退出码 143），测试文件与日志保留。

| 验收项 | 本轮结果 |
| --- | --- |
| 打开加号并打开原生文件选择器 | 未验证 |
| 取消选择器，草稿不变 | 未验证 |
| 选择文本文件，显示附件 | 未验证 |
| 移除附件，草稿不变 | 未验证 |
| 大小超限提示及草稿保留 | 未验证 |
| 数量超限提示及草稿保留 | 未验证 |

证据：[窗口截图](../../build/replica/composer-attachments-manual-20261121/00-window.png)、[输入未生效截图](../../build/replica/composer-attachments-manual-20261121/01-input-attempt-no-change.png)、[机器记录](../../build/replica/composer-attachments-manual-20261121/report.json)、[启动日志](../../build/replica/composer-attachments-manual-20261121/app.log)。图片仅用于完整窗口证据，不进入组件像素比较器。

## 待实测疑点与补验顺序

改动前静态源码显示 `chooseComposerAttachments()` 将单次结果 `.distinctBy { it.path }.take(MaxFiles)` 截至 8 个，再交给 controller；controller 在合并后的数量大于 8 时报告“附件数量超过限制”。后续手动验收确认了单次选 9 个被静默截断，以及累计超限整批被拒绝。2026-11-22 已移除这两类数量限制；上述观察只说明改动前行为。

文件大小在发送前材料化时检查，选择 `oversize.txt` 本身未必出现错误。下一次必须分别记录“刚选择后”和“尝试提交后”的实际状态，不把两个阶段混为一谈。

控制接口恢复后按以下顺序逐项操作并截图：

1. 输入固定草稿，打开加号和原生选择器，取消后核对完整草稿。
2. 选 `sample.txt`，核对附件名称；移除附件，核对草稿。
3. 选择 `oversize.txt`，记录选择后的状态；用仅指向本机无效端点的测试模型尝试提交，核对大小提示、草稿和附件是否保留。
4. 空附件时一次选择 9 个小文件，记录是否静默截取；另测已有 `sample.txt` 时选择 8 个不同小文件，核对总量超限提示、原附件与草稿保留。

此次前后核对 1178 项源码／输入散列均未变化，已收口菜单、编译配置和测试代码未修改。原版采集、Compose 测试导出和离线比对保持独立，本轮均未执行。

## 控制恢复与完整应用实测

后续使用 `scripts/compose-hot-reload/run.sh app` 启动完整应用，继续使用隔离 home、本机无效模型端点、1000×680 浅色窗口。应用 PID 20935，主窗口 6336；MCP 连通，`buildContinuous=false`，reload 次数为 0，没有启动自动循环。结束时正常关闭测试应用，启动进程退出码 0。

原生连接失败包含两个独立层面：

- Java 进程报告 `MainKt`／`com.jetbrains.jbr.java`，bundle URL 指向 JBR 的 `bin/java`，LaunchServices 按该 bundle ID 查找返回 nil；Dev Tools 还使用相同名称／bundle ID。原生连接器的名称／bundle 解析未能连接，不等于 Java 窗口不存在。
- 权限结果取决于实际执行入口。用户提供的截图显示辅助工具已开启辅助功能；后续诊断也确认 AX／PostEvent 可用。临时编译程序与解释执行 Swift 曾返回不同权限结果，不能笼统归因于“未授权”。

实际可用路径是：Compose MCP 输入草稿、读取语义树及点击组件；现有 `FixturePointer` 打开加号／文件项；原生选择器按 PID 定位并置前，用带正常按下／释放间隔、click count 的 CGEvent 选择文件，用 AXPress 取消或确认。仅设置 `AXSelectedRows` 虽能高亮行，却未使 Open 可用，因此没有把该方式计作成功选择。模态选择器打开时 attach 命令可能等待至关闭，不应直接判断为死锁。截图前用 `FixtureFront` 置前完整应用，避免拍到 IDE 遮挡。

证据目录：[composer-attachments-mcp-20261121](../../build/replica/composer-attachments-mcp-20261121/)。其中保留 MCP 动作记录、语义树、截图、诊断输出及临时 Java／Swift 辅助工具源码。坐标与 PID 仅适用于此次窗口，重跑必须重新获取。

固定草稿为 `附件验收草稿：取消、移除、超限后必须保留。`。

| 手动场景 | 实测结果 | 证据 |
| --- | --- | --- |
| 加号 → 文件和文件夹 | 打开真实 macOS 原生选择器 | [选择器](../../build/replica/composer-attachments-mcp-20261121/03-native-picker.png) |
| 取消选择器 | 无附件，草稿逐字保留 | [取消后](../../build/replica/composer-attachments-mcp-20261121/04-cancelled.png) |
| 选择 sample.txt | 显示文件名和移除入口，草稿保留 | [选择后](../../build/replica/composer-attachments-mcp-20261121/19-sample-visible.png) |
| 移除 sample.txt | 附件消失，草稿保留 | [移除后](../../build/replica/composer-attachments-mcp-20261121/20-removed.png) |
| 选择 524289 字节 oversize.txt | 允许先加入；选择后无大小提示 | [加入后](../../build/replica/composer-attachments-mcp-20261121/24-oversize-added.png) |
| 提交 oversize.txt | 发送被阻止，草稿及附件保留；悬停加号显示“文件 oversize.txt 超过大小限制” | [大小提示](../../build/replica/composer-attachments-mcp-20261121/48-size-hover.png) |
| 单次选 9 个不同小文件 | 原生选择器确实选中 9 个，返回后只保留 file-01 至 file-08，无数量错误提示 | [9 个选中](../../build/replica/composer-attachments-mcp-20261121/31-nine-selected.png)、[结果树](../../build/replica/composer-attachments-mcp-20261121/32-nine-result.tree.json) |
| 已有 8 个，再选择 sample.txt | 新附件未加入，原 8 个和草稿逐字保留；悬停加号显示“附件数量超过限制”，发送不可用 | [数量提示](../../build/replica/composer-attachments-mcp-20261121/36-overcount-hover.png) |
| 移除后的恢复 | 依次移除附件后草稿仍在；最终移除超大附件后错误 tooltip 消失、发送按钮恢复蓝色可用外观 | [恢复后](../../build/replica/composer-attachments-mcp-20261121/49-final-recovered.png) |

## 待处理项与证据边界

1. **附件没有固定数量上限。** 改动前的静态与运行时记录仍作为历史证据保留；当前桌面选择器、controller 和 materializer 不按附件总数截断或拒绝。发送前材料化按累计文件字节数、文本字符数及元数据／提示词包装开销设预算，超出时拒绝并保留草稿与附件。后端限制未验证。
2. **错误提示仅在加号悬停显示。** 改动前大小／累计数量超限后的默认状态没有可见说明，发送按钮变淡；悬停加号才显示原因。当前数量超限分支已移除，大小错误仍需在当前实现复验其可发现性。
3. **多附件在当前宽度显示不全。** [8 个附件截图](../../build/replica/composer-attachments-mcp-20261121/32-nine-result.png) 中第 6 个被裁切，第 7、8 个不可见；语义树仍含全部 8 个，第 7、8 个可见 bounds 为零。现有附件 Row 没有换行或滚动设置。后续可独立验证长名称和窄窗口，再决定呈现方式。

截图 `18-sample-attached.png` 被 IDE 遮挡，排除视觉验收，使用 `19-sample-visible.png`。MCP 点击返回后立即读取的树可能早于重组，截图又晚于树；例如 `49-final-recovered.tree.json` 仍是点击前附件状态，而 PNG 已显示移除结果。机器报告只将单独 snapshot 获取的稳定树用于状态断言，移除后的视觉结果单独注明，不能把两者视为原子快照。

本次未采集原版、未运行组件导出或离线像素比较，以上是完整 Harness 的行为与可用性记录，不能标为原版一致性结论。合成临时模型及测试文件也不代表真实模型行为。二进制／不可读文件、目录选择、长文件名和附件去重仍待补验。

1178 项源码／构建输入散列核对无变化，已收口菜单及编译配置未改。机器记录见 [report.json](../../build/replica/composer-attachments-mcp-20261121/report.json)。原版采集、Compose 导出和离线验收继续独立，未开启自动循环。
