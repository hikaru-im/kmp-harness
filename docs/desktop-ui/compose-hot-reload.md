# Compose Hot Reload MCP

用这个入口调试正在运行的 JVM Compose 窗口。预览渲染 `apps/shared` 的真实 Composer（含模型和推理强度菜单），使用示例模型与本地窗口状态，不需要启动完整桌面应用或后端。Kotlin Toolchain 负责构建和重载，MCP 使用 JetBrains 发布的 `hot-reload-mcp:1.2.0`。服务端与启动目标使用相同的 Hot Reload 版本。

1. 在项目根目录启动所需的窗口，把终端保持打开：

   ```sh
   sh scripts/compose-hot-reload/run.sh preview
   ```

   验证完整桌面应用时，可以用本机临时目录隔离设置和会话：

   ```sh
   test_home=$(mktemp -d "${TMPDIR:-/tmp}/harness-chr.XXXXXX")
   sh scripts/compose-hot-reload/run.sh app --home "$test_home" --window-size 1000x680 --theme light
   ```

   `--home` 需位于支持私有文件权限的卷。本机 NTFS 项目卷上的测试目录曾被 `settings.yaml` 的权限检查拒绝。

2. 从项目根启动 MCP 客户端。Codex 从可信项目的 `.codex/config.toml` 读取 `compose-hot-reload`；支持 `.mcp.json` 的客户端也有同名配置。当前会话没有出现新工具时，重新打开项目会话。其他客户端可用 `sh scripts/compose-hot-reload/serve.sh` 作为 stdio 启动命令。第一次运行可能需要下载依赖。
3. 需要活体窗口操作时调用 `status`，确认 `connected: true` 和 `buildContinuous: false`；未连接先自主排障，文档维护或离线验收无此前置条件。用 `list_windows` 找到 `Harness Composer Preview` 或 `KMP Harness`。修改并保存 Compose 源码，再按需调用 `reload`。如果工具返回 `reloading`，检查 `status`，等 `reloadState` 恢复为 `ok` 且 `successfulReloads` 增加；可以查看 `build/compose-hot-reload/session.chr.log` 确认构建进度。用 `get_semantic_tree` 或 `take_screenshot` 核对界面变化。
4. 关闭窗口结束会话。`preview` 和 `app` 共用 `build/compose-hot-reload/session.pid`，一次只运行一个。启动器会打印实际构建目录；首次使用新目录需要完整构建。

启动器没有启用连续构建或后台常驻循环，不妨碍 agent 在已交办范围内多轮修改、调用 `reload` 和验证。Toolchain 0.14.1 在 Compose 热重载模式下会自动监听源码；现有入口在本次启动的临时 CLI 目录中屏蔽该版本的文件监听，保留官方的 MCP 重编译请求，不修改全局缓存。脚本支持 macOS 和 Linux，需要本地 JDK 17 或更新版本（`JAVA_HOME` 或 `PATH` 中的 `javac`）。普通桌面运行使用 `./kotlin run -m jvm-app --no-compose-hot-reload`。

原版 CDP 采集、Compose 测试导出和离线验收仍按[桌面 UI 复刻工作流](replica-workflow.md)单独运行；MCP 临时截图不会写入它们的目录。

## 构建目录与重载耗时

macOS 默认使用 `~/Library/Caches/kmp-harness/compose-hot-reload/<项目路径的 SHA-256>/<模块名>`。这样即使源码在外接 NTFS 卷上，编译产物和增量快照也能留在本机缓存卷。Linux 默认使用 `build/compose-hot-reload/toolchain/<模块名>`。可以通过 `HARNESS_HOT_RELOAD_BUILD_ROOT` 指定本机缓存根目录（绝对路径，每个 checkout 用单独的目录，脚本会追加模块名）。启动与重编译共享 `KOTLIN_TOOLCHAIN_BUILD_DIR`；普通构建和 MCP 的会话文件路径不变。

这台机器的旧 NTFS 构建日志中，多个未变更模块从同一 `runtime` 类目录读到了不同的文件集合，触发了 31 个模块重编。`tools` 有正确的 `session` 编译依赖，但该卷上的 Java 目录遍历可漏掉 `SessionId.class` 和 `SessionEventKey.class`：144 次并发遍历中有 120 次漏掉这两个类，按路径检查却都能找到；APFS 上的对照遍历没有漏报。

将构建产物移到 APFS 后，完整应用中手动修改及还原 Composer 的「选择模型」文案，两次都只重编 `shared` 和直接依赖它的 `jvm-app`（111 秒、89 秒）。同一窗口、同一 JVM 收到两次成功重载，零失败。Kotlin Toolchain 0.11.1 对这两个任务仍执行整模块编译，其中 `shared` 分别花了约 77 秒和 62 秒。构建和 MCP 记录见 `build/compose-hot-reload/full-app-perf/`。

2026-11-20 手动验证（Kotlin Toolchain 0.11.1）：预览和完整 `jvm-app` 均通过 MCP 查窗、读取语义树、截图及手动热重载。完整应用使用临时 `--home`，在同一窗口和 JVM 进程中验证了共享 Composer 的「选择模型」按钮文案变更和还原。

## 文件级增量与升级验证

Kotlin Toolchain 从 [0.12.0](https://youtrack.jetbrains.com/issue/KTC-4511) 起接入 Kotlin/JVM 文件级增量编译。隔离副本用 Toolchain 0.14.1、Kotlin 2.4.20 和 `kotlin.compileIncrementally: true` 跑通了完整应用，但修改及还原 `shared` 的 Composer 公共源码时，编译器两次都因 [KT-62686](https://youtrack.jetbrains.com/issue/KT-62686) 回退到整模块编译，各编译 162 个 Kotlin 文件。这是 Kotlin 对跨平台公共源码的正确性保护。下游 `jvm-app` 检查到编译接口没变，两次都没有重编 Kotlin 源文件。

隔离副本的 MCP 手动重载用时分别为 45.3 秒和 42.9 秒，旧版 APFS 基线为 111.4 秒和 88.7 秒。记录见 `build/compose-hot-reload/full-app-file-ic/`。

主项目升级到 0.14.1 后，以相同的 Composer 文案改动复测：手动更新 59.7 秒，还原 52.5 秒。同一 JVM、同一窗口收到两次重载，保存本身没有触发重编，源码字节一致。两次都因 `KT-62686` 整编了 `shared` 的 162 个 Kotlin 文件，`jvm-app` 没有重编 Kotlin 源文件。第一次重编期间，完整应用后台的 Git 检查出现两次 `NoClassDefFoundError`；重载完成后文案正常更新。记录见 `build/compose-hot-reload/full-app-0141/`。

固定各应用的 Compose 版本后，再次确认同一窗口内可以更新和还原文案。该轮与 iOS 构建并行，重载用时 132.1 秒和 65.8 秒，不能用作空闲环境下的耗时比较。这轮没有复现上述类加载错误，但在确认还原之后，JBR 的 G1 GC 线程发生一次 `SIGBUS`，原因尚未确定。记录见 `build/compose-hot-reload/full-app-0141/final-config/`。

同一工具链下，用 `shared/src@jvm` 的 `DesktopShellLayoutStore.kt` 做对照：临时给布局 JSON 加尾部换行，通过完整 `jvm-app` 的侧栏开关触发保存，确认更新后有换行、还原后与基线逐字节一致。两次手动 `reload` 分别耗时 10.78 秒和 4.91 秒（从发出请求到 `status` 确认成功）；两次都只编译了这一个 `shared` Kotlin 源文件，`jvm-app` 没有重编 Kotlin 源文件。上一轮公共源码用时 116.35 秒和 65.11 秒，各编译 162 个 `shared` Kotlin 文件。记录见 `build/compose-hot-reload/full-app-0141/jvm-source-ic/`。

## 在完整应用中打开推理菜单

用新的本机临时 `--home`，在启动前写入以下 `settings.yaml`。测试模型使用已知的 `o3-mini` 能力，端点只指向本机。这个配置用来渲染菜单，不能用来发消息。

```yaml
llm-koog:
  providers:
    openai-responses:
      provider: openai-responses
      displayName: Harness MCP Local Test
      api: openai-responses
      baseUrl: http://127.0.0.1:9/v1
      credential:
        name: HARNESS_MCP_LOCAL_TEST_KEY
      selectedModelId: o3-mini
      models:
        - id: o3-mini
          name: MCP Reasoning Test
          input: [text]
          reasoningEfforts: [low, medium, high]
          defaultReasoningEffort: medium
```

在同一临时目录的 `.credentials.yaml` 写入 `HARNESS_MCP_LOCAL_TEST_KEY: local-fixture-no-inference`，两个文件的权限都设为 `600`。启动后打开 Composer 的「推理」按钮，再点菜单里的 `MCP Reasoning Test` 进入模型列表。用语义树定位测试模型行和 `live-composer-effort-slider`；要检查悬停，需让指针进入模型行或滑杆旋钮，单看语义树无法证明视觉变化。在 macOS 上使用 MCP 截图前，把测试窗口置前，避免截到遮挡它的其他窗口。

2026-11-20 完整应用验证：用临时颜色分别验证了模型行和推理旋钮的默认、悬停四个状态，还原源码后在同一窗口和 JVM 中确认四个状态均恢复。悬停由测试进程内的 AWT 指针事件触发，图片经 MCP 获取。首次恢复重载曾在 `tools` 模块编译失败，手动重试通过。截图与记录保存在 `build/compose-hot-reload/full-app-menus/`，未用于离线复刻验收。

临时 AWT 指针代理的源文件保存在 `scripts/compose-hot-reload/FixturePointer.java`，按需编译到临时目录并打包为 `Agent-Class: FixturePointer` 的 JAR，再附着到隔离测试进程。参数为 `hover,x,y` 或 `click,x,y`，坐标相对 `KMP Harness` 窗口；hover 只发 MOUSE_MOVED，click 才发按下和释放，未知动作会报错。不要继续使用忽略动作名的旧代理。验收悬停时同时核对截图有预期变化、选中模型及滑杆值不变、弹层没有切换；保留 JVM 输出的 POINTER_ACTION/POINTER 事件记录。此代理只处理单次人工触发的输入，不开启自动循环。

整仓 JVM 修通后，用 Toolchain 0.14.1 和 MCP 1.2.0 在完整 `jvm-app` 中复测。临时 `o3-mini` 提供低、中、高三档推理强度。模型行和推理旋钮的默认与悬停样式均在修改后刷新，恢复后四个采样区域与基线一致，源码 SHA-256 一致。同一窗口和 JVM 中，修改和还原两次手动 `reload` 分别耗时 116.35 秒和 65.11 秒（从发出请求到 `status` 确认成功），零失败。两次均因 `KT-62686` 整编 `shared` 的 162 个 Kotlin 文件；`jvm-app` 检查了依赖接口，未重编 Kotlin 源文件。截图、耗时和编译记录见 `build/compose-hot-reload/full-app-0141/menu-recheck/`。
