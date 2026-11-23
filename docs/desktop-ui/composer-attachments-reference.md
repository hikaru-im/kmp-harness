## 已固定的输入

继续使用完整 Harness 实测的 11 个文件，文件位于 `apps/jvm-app/build/manual-attachment-fixtures/`：`sample.txt` 为 36 字节，`oversize.txt` 为 524289 字节，`count/file-01.txt` 至 `file-09.txt` 各 7 字节。已读取并保存 SHA-256，未重新生成文件。

清单：[fixture-manifest.json](../../build/replica/codex-attachments-reference-20261121/fixture-manifest.json)。受阻记录：[capture-status.json](../../build/replica/codex-attachments-reference-20261121/capture-status.json)。固定草稿：`附件验收草稿：取消、移除、超限后必须保留。`

## 原版手动采集清单

使用独立空白草稿，不覆盖已有工作；记录版本、主题、窗口尺寸。每项分别保存动作前后截图、附件名称及草稿全文，超限同时采集默认状态和加号／发送按钮悬停状态。原版阈值未知，524289 字节与 9 个文件只代表 Harness 的超限输入，不能预先认定原版也应拒绝。

| 场景 | 完整 Harness 已有证据 | Codex App |
| --- | --- | --- |
| 打开文件选择器后取消 | 草稿不变，无新增附件 | 未采集 |
| 选择 sample.txt | 显示附件，草稿不变 | 未采集 |
| 移除 sample.txt | 附件消失，草稿不变 | 未采集 |
| 选择 oversize.txt | 允许加入，选择时无错误 | 未采集 |
| 超大文件提交及提示 | 提交被阻止；悬停加号显示大小超限；附件及草稿保留 | 未采集 |
| 空附件时单次选择 9 个 | 静默保留前 8 个 | 未采集 |
| 已有 8 个，再添加 sample.txt | 拒绝新增；悬停加号显示数量超限；原附件和草稿保留 | 未采集 |
| 当前窗口下多附件显示 | 第 6 个裁切，第 7、8 个不可见 | 未采集 |

原版可能接受 Harness 判为超限的文件，因此提交阶段应独立确认是否会产生真实请求，不能照搬 Harness 的本机无效端点条件。没有实际执行的提交阻止或草稿保留不能记为通过。

采集完成后才运行独立离线核对；对比行为和提示位置，窗口条件不等价时不作像素结论。此次没有修改界面或编译配置，没有启动自动循环。
