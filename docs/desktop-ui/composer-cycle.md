# Composer 有限轮次验收循环

2026-11-21，按用户要求增加可选循环入口：[cycle.mjs](../../scripts/replica/cycle.mjs)。这是可重复运行的自动回归与证据检查入口，不是 agent 自主工作循环：脚本自身不采集原版、不操作完整窗口、不自动修复源码，真实输入法等仍需独立验收。在已交办范围内，agent 可自主选择套件、读报告、补采证、修复并重验，无需为每轮另行征求授权。

## 范围

| 套件 | 自动执行内容 | 仍待独立验证 |
| --- | --- | --- |
| `p0` | 7 项 Composer 输入／快捷键／发送阻塞／停止 UI 测试，6 项 controller 失败恢复／防重复／草稿／停止测试 | 真实 IME、原版对应状态采集、完整窗口焦点、真实请求链路 |
| `extended` | P0 加上加号／权限／布局 UI 用例、完整 Harness 的替身连接测试、菜单栈、文件读取、能力解析、请求意图及附件材料化测试 | 原生文件选择器、真实运行时权限、完整窗口 P1/P2 未覆盖项 |
| `menus` | 按显式提供的基准，先调用 Compose 导出测试，再调用独立离线比较器 | 原版采集及完整 `jvm-app` 验收 |

P0 尚无对应的原版状态基准和 Compose 状态导出器；现有菜单导出只覆盖菜单。报告始终保留 `fullAcceptance: PENDING` 和人工关卡，不能凭自动套件 PASS 将整个 Composer 清单标为完成。替身连接中的 prompt 是测试回调，不会向真实模型发消息。

菜单套件是可选回归，不默认加入 P0。已收口的约 1 px 差异不触发源码调整。空等级比较器仍会报告保留的 `DIFF`，本次脚本运行在该处停止并留下报告；agent 记录该结论后可继续其他独立已交办任务，不放宽容差、自动刷新基准或把 DIFF 当成 PASS。

## 使用

脚本默认只打印计划，不运行测试；这是命令行保护，不是要求用户逐轮批准。指定已有的本机构建缓存，以及尚不存在的输出目录：

```sh
node scripts/replica/cycle.mjs \
  --suite p0 --rounds 2 \
  --build-dir "${TMPDIR}kmp-jvm-0141.s80chJ/build" \
  --out build/replica/composer-cycle-next
```

上述构建缓存是本机已用路径，其他机器换成自己的 `./kotlin` 构建目录。agent 核对计划后，可在同一命令加 `--execute` 实际运行。每轮串行执行，分别写 `round-1/`、`round-2/`，默认一轮，最多五轮；这是重复稳定性回归，没有文件监听或常驻进程。

```sh
node scripts/replica/cycle.mjs \
  --suite p0 --rounds 2 \
  --build-dir "${TMPDIR}kmp-jvm-0141.s80chJ/build" \
  --out build/replica/composer-cycle-next \
  --execute
```

菜单原版采集仍单独执行 [复刻工作流](replica-workflow.md) 的第一步。已有基准可明确传入：

```sh
node scripts/replica/cycle.mjs \
  --suite menus --rounds 1 \
  --menu-reference build/replica/composer-manual.gVklRR/reference \
  --build-dir "${TMPDIR}kmp-jvm-0141.s80chJ/build" \
  --out build/replica/composer-cycle-menus-next \
  --execute
```

`--empty-reference build/replica/composer-entry-reference` 可启用空等级合成场景。两种 reference 参数也可加在 `p0`／`extended` 后，在测试完成后执行菜单导出和离线检查。脚本从不调用 `extract.mjs`；导出和比较是独立子进程与日志，比较器仍只读取证据。

## 停止和结果

- 测试失败、没有测试、跳过测试、指定方法数不符、离线 DIFF、基准变化或超时立即结束本次脚本运行，后续阶段和轮次不运行。agent 应先读报告或错误，保留失败证据；在已交办范围内修复后可主动以新输出目录重验，不需等待用户逐轮批准，也不让脚本静默重试掩盖失败。
- 每个步骤默认超时 900 秒，可用 `--timeout-seconds 1..3600` 指定。Ctrl+C 终止当前子进程组，报告记录中断。`cycle.mjs` 自身不会提交、修改构建配置或调用 MCP reload；agent 的后续操作遵循任务授权与 [复刻工作流](replica-workflow.md)，提交仍需既有明确授权，绝不自动 push 或创建 PR。
- 同构建目录使用 `.composer-cycle.lock` 排斥第二个循环；它不替代 Toolchain 自身锁，也不协调用户另开终端运行的普通 `./kotlin`。异常强制杀进程留下的锁需先确认 owner.json 中的进程已结束，再手动清理。
- 基准、构建目录和输出目录必须分离。每步前后核对整个基准目录散列，包括 PNG；已存在的输出目录不会覆盖。
- `plan.json` 保存具体命令，`report.json`／`report.md` 保存每轮阶段、状态、测试数、耗时、日志与待验项目。退出码 0 表示所选自动阶段全部通过，1 表示 FAIL／DIFF／TIMEOUT，2 为配置或运行错误，130 为中断；0 不等于整个产品验收完成。

控制器自检：

```sh
node --test scripts/replica/cycle.test.mjs
```

真实输入法、原生文件对话框、完整窗口遮挡与焦点、成功发送／停止路径仍按 [Composer 验收清单](composer-acceptance.md) 分批补齐。后续若要做到自动操作完整应用，需要再接可控本地响应和窗口驱动，并逐项证明观察信号可靠，不能用重复跑组件测试代替。

## 首次试跑结果（2026-11-21）

控制器自检 10/10 通过，涵盖显式启动与轮次限制、零／缺失／跳过测试拦截、导出和比较分阶段、基准图片变化、超时和中断、失败后不进入下一阶段、每轮目录隔离及锁释放。

实际启动 `p0 --rounds 2`，第一轮在 controller 阶段停止，第二轮没有执行：

| 阶段 | 结果 |
| --- | --- |
| P0 UI | 7/7 通过；约 151.9 秒，包含首次 jvm-app 测试构建 |
| P0 controller | 4/6 通过；约 38.1 秒 |
| 第二轮 | 未运行，因第一轮失败而停止 |

首次试跑停止时保留原始断言，未自动重试或改写测试：

- `editsDuringCreateAndLocalCompletionArePreserved`：预期 `WaitingForLocalIdle`，实际 `Creating`，测试源码第 785 行。
- `stopAcknowledgementReleasesLocalWaitAndTheHostSettlesIdle`：预期非 null，实际 null，测试源码第 885 行。

首次试跑时尚未判定原因，未据此声称真实窗口必然复现。后续按用户要求完成断点排查与测试同步修复，见 [controller 排查记录](composer-controller-regression.md)；原始失败证据继续保留。

[本机试跑报告](../../build/replica/composer-cycle-p0-20261121/report.md) · [机器可读结果](../../build/replica/composer-cycle-p0-20261121/report.json) · [失败日志](../../build/replica/composer-cycle-p0-20261121/round-1/p0-controller.log)。`extended` 和菜单套件已接入入口，本次未实际执行；菜单仍沿用之前的收口结论。本轮未启动原版采集、完整应用操作或源码自动修复。

## 修复后两轮 P0（2026-11-21）

断点确认两项失败都是测试同步假设过时：附件预处理使用真实 `Dispatchers.Default`，`runCurrent()` 返回时创建／本地完成等待尚未进入。保留业务断言，改为等待假操作发出的阶段信号；停止测试额外检查可停止状态、取消目标和本地等待次数。生产实现和循环选择器未改，详见 [排查记录](composer-controller-regression.md)。

先定向验证两项测试：2/2 通过。随后在新目录执行 `p0 --rounds 2 --execute`：

| 轮次 | UI | controller | 阶段耗时合计 |
| --- | --- | --- | --- |
| 1 | 7/7 PASS，103.015 秒 | 6/6 PASS，40.496 秒 | 143.511 秒 |
| 2 | 7/7 PASS，8.906 秒 | 6/6 PASS，5.623 秒 | 14.529 秒 |

共 26 次 P0 用例执行通过，0 失败／跳过／中止；循环退出码 0，完成后释放锁。耗时包含各阶段的 Toolchain 启动、必要编译和测试；不能直接作为热更新或纯测试耗时。此次没有失败后的自动重试，旧失败目录保留。

[两轮报告](../../build/replica/composer-cycle-p0-fixed-20261121/report.md) · [机器可读结果与日志路径](../../build/replica/composer-cycle-p0-fixed-20261121/report.json)。报告仍标记 `fullAcceptance: PENDING`。原版采集、Compose 导出、离线比较未在此次 P0 中启动，继续独立；已收口菜单和编译配置散列核对无变化。

## 首轮 extended（2026-11-21）

按用户要求执行 `extended --rounds 1 --execute`，在首个失败阶段停止，退出码 1，锁已释放。没有自动重试，没有继续后续阶段。

| 阶段 | 结果 | 耗时（含 Toolchain 启动及必要构建） |
| --- | --- | --- |
| P0 UI | 7/7 PASS | 8.809 秒 |
| P0 controller | 6/6 PASS | 6.497 秒 |
| P1 UI | 6/6 PASS | 7.911 秒 |
| 完整 Harness 替身连接 | 5/6，1 FAIL | 14.047 秒 |
| 菜单栈、桌面附件读取、能力、推理请求意图、附件材料化 | 未执行，因前一阶段失败而停止 | — |

本轮实际执行 25 项，24 通过、1 失败，0 跳过／中止。P1 UI 通过项包括加号菜单可用／不可用项、文件选择器回调及菜单关闭、权限选择／选中状态／Escape 关闭，以及三项布局和编辑状态用例。权限用例使用本地偏好，文件选择器用例使用回调替身；不能据此标记原生文件对话框、文件内容处理或运行时权限已验收。

完整 Harness 替身连接通过了切主机隔离、最近会话列表及选择、切线程拒绝旧历史、断连重连和会话权限偏好隔离。唯一失败是 `homeCreatesWithCatalogModelThenPromptsTheReturnedIdAndEntersThread`：调用 `chooseLiveTestModel()` 时，在测试源码第 256 行找不到 `live-composer-model-select`。

### 原因判断：测试辅助函数的菜单路径过时

证据链来自本轮失败堆栈与当前源码：

1. [测试辅助函数](../../apps/jvm-app/test/im/hikaru/harness/desktop/LiveHarnessConversationInteractionTest.kt) 第 255–256 行先点击 `live-composer-model`，随后无条件点击 `live-composer-model-select`。原来的“先进入推理菜单，再打开模型列表”路径被写死在这里。
2. 该测试的 `LiveCatalogBackend` 仅提供模型目录，未配置选中的模型；[HarnessApp](../../apps/shared/src/im/hikaru/harness/client/app/HarnessApp.kt) 第 852–862 行的新会话模型初始值为 null，仅从明确的 `selectedModelId` 取得默认模型。
3. [当前工具栏](../../apps/shared/src/im/hikaru/harness/client/app/ConversationComposerToolbar.kt) 第 81 行在未选模型时得到空 efforts，第 225–227 行直接打开 `ComposerPopup.Models`。`live-composer-model-select` 只在另一分支的推理菜单中创建（第 295–306 行），因此等待更久也不会使它出现在当前模型列表里。
4. 错误发生于上述第二次点击，尚未执行测试后面的权限／推理选择、创建、prompt、进入线程和完成等待断言。此次失败不构成这些生产路径有缺陷的证据，也不证明其通过。

建议下一步只更新该辅助函数：对于这个明确“未选模型”的 fixture，打开入口后直接等待并选择目标模型行，保留选择支持等级模型后进入推理菜单、Escape 关闭，以及后续真实经过 Harness 的创建参数／回执／会话路由断言。不通过重新引入旧菜单层级、增大超时或设置默认模型绕过失败。本轮按“失败就停、先判断”的要求未修改测试或生产代码，也未进行修复后复跑。

[本轮报告](../../build/replica/composer-cycle-extended-20261121/report.md) · [机器可读结果](../../build/replica/composer-cycle-extended-20261121/report.json) · [失败日志](../../build/replica/composer-cycle-extended-20261121/round-1/p1-app-fixtures.log)。排查证据和源码快照散列位于 `build/replica/composer-extended-investigation-20261121/`；本轮前后核对的 1178 项文件均未变化，包含已收口菜单、现有编译输入及回归脚本。只更新验收文档与证据，原版采集、Compose 导出和离线验收均未启动，继续独立；`fullAcceptance` 保持 `PENDING`。

## 选择模型辅助函数修复（2026-11-21）

按后续要求，只移除 `chooseLiveTestModel()` 中打开入口后的 `live-composer-model-select.performClick()`，增加注释说明未选模型直接进入模型列表。保留目录异步加载等待、目标模型选择、Escape 关闭，以及调用方全部创建、发送、推理参数、返回会话 ID 路由、进入线程、回执等待与后续草稿断言。没有设置默认模型、放宽断言或改动生产菜单。

定向运行 `LiveHarnessConversationInteractionTest.homeCreatesWithCatalogModelThenPromptsTheReturnedIdAndEntersThread`：1/1 PASS，0 跳过／中止／失败，JUnit 执行 3.823 秒（不含构建）。这验证了原失败来自测试辅助函数沿用旧路径，并实际执行了后续 Harness 替身链路断言。[定向日志](../../build/replica/composer-model-path-fix-20261121/focused-after.log)；修改前源码、精确差异及散列保存于 `build/replica/composer-model-path-fix-20261121/`。

随后在新输出目录执行一轮 `extended`，9 个阶段全部通过：

| 阶段 | 结果 | 耗时（含构建） |
| --- | --- | --- |
| P0 UI | 7/7 PASS | 147.098 秒 |
| P0 controller | 6/6 PASS | 7.079 秒 |
| P1 UI：加号、权限、选择器回调、布局及编辑状态 | 6/6 PASS | 8.586 秒 |
| 完整 Harness 替身连接 | 6/6 PASS | 12.700 秒 |
| 菜单栈 | 1/1 PASS | 8.128 秒 |
| 桌面附件读取 | 1/1 PASS | 5.916 秒 |
| 模型能力与显示逻辑 | 9/9 PASS | 5.456 秒 |
| 推理请求意图 | 1/1 PASS | 7.960 秒 |
| 附件格式化与材料化限制 | 2/2 PASS | 5.464 秒 |

本轮 extended 共 39/39 通过，0 跳过／中止／失败，阶段耗时合计 208.387 秒；退出码 0，锁已释放，没有自动重试。首阶段包含重新编译，耗时不能当作纯测试时间。

附件验证已实际跑到：临时普通文件的 UTF-8 文本读取、保留请求正文并转义文件元数据、拒绝超出文件数量及内容大小限制。原生选择器交互、更多异常文件与完整窗口附件操作仍属于独立待验项；这三项附件测试不代表整个附件流程验收完成。

[修复后 extended 报告](../../build/replica/composer-cycle-extended-fixed-20261121/report.md) · [机器可读结果及各阶段日志](../../build/replica/composer-cycle-extended-fixed-20261121/report.json)。前后核对 1178 项源码／输入，仅目标测试文件变化；已验收的 6 项源码／配置和 229 项输入散列均保持一致，回归脚本未修改。`verification.json` 记录最终核对结果。原版采集、Compose 导出和离线比对仍独立，本轮未启动；`fullAcceptance` 继续为 `PENDING`。
