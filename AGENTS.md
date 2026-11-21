
<!-- CODEGRAPH_START -->
## CodeGraph

In repositories indexed by CodeGraph (a `.codegraph/` directory exists at the repo root), reach for it BEFORE grep/find or reading files when you need to understand or locate code:

- **MCP tool** (when available): `codegraph_explore` answers most code questions in one call — the relevant symbols' verbatim source plus the call paths between them, including dynamic-dispatch hops grep can't follow. Name a file or symbol in the query to read its current line-numbered source. If it's listed but deferred, load it by name via tool search.
- **Shell** (always works): `codegraph explore "<symbol names or question>"` prints the same output.

If there is no `.codegraph/` directory, skip CodeGraph entirely — indexing is the user's decision.
<!-- CODEGRAPH_END -->

## Codex 桌面 UI 复刻

- 只复刻实测的样式、文案和交互，不添加原版没有的功能、文案或动画；保留 Harness 已有的产品差异。优先使用当前目标版本的实测 spec，再查行为记录、现有参考资料和实时 CDP。新行为记录触发方式、前后状态和实测动画（时长、缓动）；未测到的细节标为待验证，不猜测数值。
- 原版用 CDP 优先采证；复刻端按目标使用 Compose Hot Reload MCP 调试活体窗口、Compose UI 测试重复验证交互并导出证据。原生界面或上述工具无法覆盖的动作才降级到系统工具，记录原因并核对动作后的状态。
- 在已交办的复刻任务范围内，可为触发测试界面状态发送测试消息、创建／切换／可恢复地清理专用测试会话、调整并恢复相关设置、运行测试任务，不必逐步再问。记录触发步骤、副作用与恢复结果；临时 DOM／CSS 修改用后恢复并复核。真实用户数据删除、不可逆操作、凭据、费用或账号操作仍需确认。
- 采集与验收分开：`scripts/replica/extract.mjs` 生成原版基准，JVM Compose 测试导出实际结果，`scripts/replica/verify.mjs` 只读取两份证据并生成报告。不要为让报告通过而改写基准或放宽容差；确需更新时重新采集并说明原因。
- 使用本仓库的 `./kotlin` 和 `apps/shared/test@jvm` 导出桌面复刻证据。DOM 选择器与 Compose 语义节点在各自一侧映射为相同的部件名；先验证单个组件和实际状态，再扩大范围。
- 交互验收覆盖选择瞬间和关闭后重开两条路径；直接采集动作后的状态，不用额外点击或设置内部状态掩盖过渡差异。合成能力场景必须标注 synthetic，记录注入与恢复方法，不能作为真实模型能力证据。
- 每项工作按「读当前任务和证据 → 补采集 → 修改 → 定向验证 → 读报告 → 修复再验」推进。已交办范围内可自主组织多轮采证、修复与重验，无需另行征求循环授权。[Composer 有限轮次验收循环](docs/desktop-ui/composer-cycle.md) 仍是有次数／超时限制、失败即退出的验证工具，不会自动修复；它停止不等于整个任务停止。不改写基准，不为已收口的小差异翻修像素。命令与验收范围见 [桌面 UI 复刻工作流](docs/desktop-ui/replica-workflow.md)。
- 决策先查实测证据和实时原版；查不到时，仅对可回滚决策采用最保守默认方案，记录问题、选择、理由与回滚方式后继续，不把未测数值写成 spec。非阻塞问题附默认方案记录；同一验收项三种实质不同方案仍失败则标记阻塞、记录尝试，转做其他独立已交办任务。需确认的高风险操作或无法核实的事实矛盾只暂停相关工作。
- 任务、进度、决策和问题沿用 Kaneo 与 `docs/desktop-ui/` 现有验收记录，不新建平行的根目录 tracker。提交按既有明确授权和任务粒度执行；未授权不提交，绝不自动 push 或创建 PR。
- 可按需使用 [Compose Hot Reload MCP](docs/desktop-ui/compose-hot-reload.md) 调试预览或完整桌面窗口，操作前确认连接并自主排障，按需调用 `reload`；文档维护和离线验收不以 MCP 连接为前提。完整应用截图、语义树及动作记录独立保存和核对，不作为组件复刻像素比较器的输入；截图须打开检查遮挡，组件导出通过不等于完整应用或原版一致。
