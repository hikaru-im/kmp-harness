# Plugins Page Acceptance Record (Codex Alignment)

Updated: 2026-12-06

## 1. Phase 0 — Original Codex Live CDP Evidence & Restore Verification

Captured against the running Codex Desktop app (`http://127.0.0.1:9222`, `app://-/index.html`), with temporary installation and verified uninstallation of `Product Design`:

- **Default & interaction captures** (`build/replica/plugins-inspect/`):
  - `codex-plugins-live.png`, `codex-plugins-add-menu.png`, `codex-plugins-detail.png`
  - `interactions/01-sidebar-search-open.png`: `自定义` + `28×28` `🔍` toggle turns blue circular pill and reveals soft-filled `搜索已安装的插件` pill.
  - `interactions/02-search-match.png` & `03-search-no-results.png`: no-match state shows centered `未找到插件` and hides the filter pill bar.
  - `interactions/04-settings-gear.png`: `⚙` opens `/settings/plugins-settings`.
  - `interactions/05-add-marketplace-dialog.png`: `添加插件市场` modal ("从 GitHub 仓库、Git URL 或本地文件夹添加", text inputs for `来源` / `Git 引用` / `稀疏路径`, no standalone "Add local plugin" modal).
- **Phase 0 installed-state, hover, dark & narrow captures** (`build/replica/plugins-inspect/phase0/`):
  - `01-card-hover-light.png`: `rounded-2xl p-2 hover:bg-text/5` (`16px` radius, `8px` outward bleed so `40×40` card icon aligns flush-left with `插件` H1 and category H2; `40px` column gap, `24px` row gap).
  - `03-list-with-installed-light.png`: `+` install button installs `Product Design` directly without a confirmation dialog, displays toast (`Product Design 插件已安装` + `立即试用`), adds `16×16` icon row under sidebar `已安装`, and replaces the card trailing `+` with `28×28` `···` (`更多操作`).
  - `04-installed-card-menu.png`: card `···` popover (`16px` radius) contains `立即试用`, `设置`, divider, red `卸载` (`rgb(145, 30, 27)`).
  - `05-installed-detail-light.png` & `06-installed-detail-menu.png`: breadcrumb (`插件 › Product Design`), `60×60` icon hero + subtitle `由 OpenAI 发布 • Explore and prototype ideas`, hero trailing controls `···` (menu with red `卸载`) + `⚙ 设置` + `立即试用`, `defaultPrompt` showcase card, `技能 10` hairline-divided icon rows, and `信息` 2-column table (`132px` label column).
  - `07-settings-plugins-installed-light.png`: `/settings/plugins-settings` (`插件 1 | MCP 4 | 技能 1`, blue toggle switch + `›`).
  - `10-list-dark.png` & `12-list-narrow-600.png`: dark surface contrast and narrow single-column + wrapped toolbar layout (theme & viewport restored immediately after capture).
- **Settings → Plugins captures** (`build/replica/plugins-inspect/settings-plugins/`):
  - `01-settings-plugins-tab-empty.png`: `/settings/plugins-settings` with 0 installed plugins automatically hides the `插件` tab and opens on `MCP N | 技能 N`, showing hairline-divided server rows (`⚙` + blue toggle switch) and `浏览目录` / `添加 ⌄` (`64×28px`).
  - `02-settings-plugins-add-menu.png`: `添加 ⌄` dropdown menu (`创建插件` [disabled], `添加插件市场`, `添加 MCP 服务器`).
  - `05-settings-mcp-edit-modal.png`: MCP editing is an inline drill-in sub-view inside the `MCP` tab (`← 返回`, `更新 <Name> MCP`, soft-red `🗑 卸载`, rounded inputs).
  - `catalog-svgs.json`: extracted exact `16×16` SVG paths for `刷新` (double-arc arrows), `设置`, and `添加 ⌄`.
- **Skills (`技能`) & Settings → Plugins → `技能` tab captures** (`build/replica/plugins-inspect/skills/`):
  - `01-skills-page-live.png`, `02-skills-page-scrolled.png`, `03-skills-personal-tab.png`: `自定义` sidebar has `@ 插件` + `📦 技能` (`16×16` isometric cube SVG extracted in `skills-page-report.json`); main page has `技能` + subtitle, `搜索技能` + `↻` + `⚙` + plain dark `添加` pill (`44×32px`, pre-fills new chat prompt), `已安装` + hairline divider + 2-column cards (`442×60px`, `rounded-2xl`, trailing `✓`), and lower scope pill tabs (`系统` / `个人`).
  - `04-skill-card-clicked.png` & `08-skill-modal-more-menu.png`: centered Skill detail modal (`40dp` icon, blue toggle switch, `···` menu, `×`, `<name> Skill`, scrollable Markdown box, soft-red `卸载` + dark `立即试用`).
  - `05-skills-search-nomatch.png`: left-aligned `找不到技能` empty/no-match state.
  - `06-after-skills-gear.png` & `07-settings-plugins-skills-tab.png`: `⚙` from `技能` opens `/settings/plugins-settings` directly on the `技能 N` tab (`搜索技能`, circular `40dp` cube icon rows, scope label, `···`, blue switch).
- **Settings → Plugins `添加 ⌄` menu & `连接至自定义 MCP` captures** (`build/replica/plugins-inspect/add-mcp/`):
  - `01-settings-add-dropdown.png` & `menu-exact.json`: right-aligned to `添加 ⌄` trigger (`right=1308` vs `1309`), `16px` radius, `29px` items, `12px` item radius, `16px` icons including exact MCP waves logo SVG for `添加 MCP 服务器`.
  - `02-add-mcp-default.png`, `03-add-mcp-stdio-bottom.png`, `http-exact.json`: `← 返回`, `连接至自定义 MCP`, rounded form cards (`名称`, `启动命令`, dynamic `参数` + `+ 添加参数`, dynamic `环境变量` `键`/`值` + `+ 添加环境变量`, `工作目录` for `STDIO`; `URL`, `Bearer 令牌环境变量`, dynamic `来自环境变量的标头` + `+ 添加变量` for `流式 HTTP`), `类型` (`应用连接到此 MCP 服务器的方式`) + `STDIO` / `流式 HTTP` segmented switcher, and right-aligned `保存`.
- **Restoration verified**: `Product Design` uninstalled via detail `···` → `卸载`; `phase0-menus-fixed.json` confirmed `restored.hasNoInstalled == true` (`未安装任何插件`).

## 2. Phase 1 — Codex-Aligned Plugin, Marketplace & Skill Data Structures

- Added [`PluginCatalogModels.kt`](../../apps/shared/src/im/hikaru/harness/client/plugins/PluginCatalogModels.kt): `PluginMarketplaceId`, `PluginMarketplaceSource` (`Local`/`Git`/`Remote`), `PluginInterface`, `PluginInstallPolicy`, `PluginAuthPolicy`, `PluginAvailability`, `PluginSource`, `CatalogPlugin`, `PluginMarketplace`, `PluginMarketplaceLoadError`, `PluginCatalogSnapshot`, `AddPluginMarketplaceRequest`, `InstallPluginRequest`, `PluginMarketplaceRepository`, and `UnavailablePluginMarketplaceRepository`.
- Added [`SkillModels.kt`](../../apps/shared/src/im/hikaru/harness/client/plugins/SkillModels.kt): `SkillId`, `SkillScope` (`System`/`Personal`/`Project`/`Plugin`), `SkillInterface`, `SkillEntry`, `SkillsSnapshot`, `SkillsRepository`, `UnavailableSkillsRepository`, `SkillsState`, and `SkillsController`.
- Extended [`PluginModels.kt`](../../apps/shared/src/im/hikaru/harness/client/plugins/PluginModels.kt): optional `ui: PluginInterface? = null` & `keywords: List<String> = emptyList()` on `InstalledPlugin`, display helpers (`displayTitle`, `summaryDescription`, `categoryLabel`), catalog state fields (`catalog`, `hasMarketplaceAdapter`) on `InstalledPluginsState`, and metadata-aware search filtering.
- Extended [`InstalledPluginsController.kt`](../../apps/shared/src/im/hikaru/harness/client/plugins/InstalledPluginsController.kt): optional `PluginMarketplaceRepository` wiring (zero fake catalog data when unbound) and list-card management support (`SetEnabled` / `RequestRemove` when `selectedId == null && canManage`, keeping `UpdateLocal` strictly guarded by `canManageDetail`).
- Extended [`DesktopUserPlugins.kt`](../../modules/bundle/desktop/src/im/hikaru/harness/bundle/desktop/DesktopUserPlugins.kt) & [`DesktopInstalledPluginRepository.kt`](../../apps/jvm-app/src/im/hikaru/harness/desktop/plugins/DesktopInstalledPluginRepository.kt): bounded parsing & validation of Codex `.codex-plugin/plugin.json` `interface` and `keywords` fields (adding `"interface"` to `MANIFEST_FIELDS`), schema v4 persistence with seamless v1..v3 migration.

## 3. Phases 2–4 — Final UI & Interaction Alignment (1-a & 2-b)

- **Icons** ([`HarnessIcons.kt`](../../modules/ui-foundation/src/im/hikaru/harness/ui/foundation/HarnessIcons.kt)):
  - Replaced `HarnessIconName.Refresh` with Codex's exact `16×16` double-arc filled SVG path (`catalog-svgs.json`).
  - Added `HarnessIconName.Skill` with Codex's exact `16×16` isometric cube SVG path (`skills-page-report.json`).
  - Added `HarnessIconName.Mcp` with Codex's exact MCP waves logo SVG (`menu-exact.json`).
- **Left `自定义` Sidebar** ([`PluginsManagementNavigator.kt`](../../apps/shared/src/im/hikaru/harness/client/plugins/PluginsManagementNavigator.kt)):
  - `自定义` (`18sp` SemiBold) + `28×28dp` circular `🔍` toggle (accent-blue active fill) revealing soft-filled `搜索已安装的插件` pill.
  - Displays `插件` (`Plug`) and `技能` (`Skill`) nav rows (`MCP` lives exclusively in **Settings → Plugins**, matching Codex).
  - `已安装` rows (`30dp` height, `31dp` pitch, `16dp` leading icon, `40dp` label inset) with `未安装任何插件` / `未找到插件` empty copy.
- **Skills Directory & Detail Modal** ([`SkillsPage.kt`](../../apps/shared/src/im/hikaru/harness/client/plugins/SkillsPage.kt)):
  - Header (`技能` + `通过任务专用技能扩展 Harness`, `搜索技能` + `↻` + `⚙` → `SettingsSection.Plugins(childTab = "skills")` + dark `添加` pill).
  - `已安装` hairline section + 2-column cards (`40dp` icon, title, 1-line description, trailing `✓`) + scope tabs (`系统` / `个人` / `项目` / `插件`), left-aligned `找不到技能` empty/no-match state, and centered `SkillDetailDialog` (switch, `···` copy Markdown, scrollable instructions box, soft-red `卸载`, dark `立即试用`).
- **Main Plugins Directory** ([`InstalledPluginsPage.kt`](../../apps/shared/src/im/hikaru/harness/client/plugins/InstalledPluginsPage.kt), [`HarnessApp.kt`](../../apps/shared/src/im/hikaru/harness/client/app/HarnessApp.kt)):
  - Removed 「仅显示已启用」 filter chip and 「添加本地插件」 UI entry / registration modal (decision 1-a; `DesktopUserPlugins` backend kept intact).
  - Toolbar: `搜索插件` pill (`240×32dp`), exact Codex double-arc `↻`, `⚙` (navigates to `PageId.Settings(SettingsSection.Plugins)`), and `添加 ⌄` (`64×32dp` pill dropdown with disabled `创建插件` and `添加插件市场` gated by `hasMarketplaceAdapter`).
  - Main catalog pane strictly renders marketplace catalog (`state.catalog`): marketplace filter chips (e.g., `公开`), flush-left `40×40dp` icon tiles (`drawBehind` `8dp` outward `16dp`-radius hover bleed, `40dp` column gap, `24dp` row gap), `+` / `···` actions; when no marketplace catalog is connected/populated, renders Codex's centered `未找到插件` empty state (`plugins-empty-state`).
- **Detail Page** ([`InstalledPluginsPage.kt`](../../apps/shared/src/im/hikaru/harness/client/plugins/InstalledPluginsPage.kt)):
  - Breadcrumb + `720dp` hero with `60×60dp` icon tile, `↻` refresh, `···` overflow menu housing red `移除登记`, `从源目录更新` secondary pill, and `启用`/`停用` primary/secondary pill.
  - Optional `PluginDefaultPromptsCard` when `ui.defaultPrompts` is non-empty, hairline-divided icon rows for Skills/Apps/Capabilities, and `132dp`-label `信息` 2-column table.
- **Settings → Plugins (`/settings/plugins-settings`)** ([`SettingsPluginsPage.kt`](../../apps/shared/src/im/hikaru/harness/client/plugins/SettingsPluginsPage.kt), [`SettingsNavigatorModel.kt`](../../apps/shared/src/im/hikaru/harness/client/shell/SettingsNavigatorModel.kt)):
  - Routed Settings `插件` row to `PageId.Settings(SettingsSection.Plugins)` rendering `SettingsPluginsPage` (with `SettingsPageTopPadding` + `verticalScroll` matching `SettingsFormFrame`).
  - Header: `插件` (`28sp`) + `管理插件、技能和 MCP`, trailing `浏览目录` (routes to `PageId.Plugins`) + `添加 ⌄` (`64×28dp`: `创建插件` [disabled], `添加插件市场`, `添加 MCP 服务器`).
  - Segmented tabs `插件 N` (auto-hidden when 0 installed plugins) | `MCP N` | `技能 N` + right-aligned tab-aware search bar (`搜索插件` / `搜索 MCP 服务器` / `搜索技能`).
  - `插件` tab rows (`40dp` icon + blue `HarnessSwitch` + `›` to detail); `MCP` tab hairline-divided server rows (`认证` + `⚙` + blue `HarnessSwitch`) and Codex inline edit sub-view (`← 返回`, `更新 <Name> MCP`, soft-red `卸载`, rounded inputs); `技能` tab rows (`40dp` circular cube icon + scope label + `···` menu + blue `HarnessSwitch`, opening `SkillDetailDialog`).

## 4. Phase 5 — Verification

- `DesktopUserPluginsTest` (`-m desktop`): **29/29 PASS** (including schema 1→4 migration and `codexPluginManifestInterfaceAndKeywordsParseAndPersistSafely`).
- `shared` (`-p jvm -m shared`): `InstalledPluginsControllerTest`, `PluginManagementControllerTest`, `SettingsNavigatorStateTest`, `SettingsPanelCatalogTest` — **ALL PASS**.
- `jvm-app` Plugins, Skills, Settings & MCP test suite (`DesktopInstalledPluginRepositoryTest`, `PluginDetailUnsupportedLabelTest`, `PluginLocalUpdateInteractionTest`, `PluginManagementInteractionTest`, `PluginRoutingInteractionTest`, `PluginsPageInteractionTest`, `PluginsPageScreenshotTest`, `SettingsPanelsInteractionTest`, `McpManagementPageInteractionTest`, `SkillsPageInteractionTest`): **52/52 PASS** (verified at both `1440×900` and narrow `600×800`).
- Visual screenshot inspection verified zero clipping/occlusion across:
  - `build/replica/plugins-inspect/shell-final/navigator-1440x900-{light,dark}.png`
  - `build/replica/plugins-inspect/shell-final/settings-plugins-mcp-1440x900-light.png`
  - `build/replica/plugins-inspect/skills-final/01-skills-page-light.png`, `02-skill-detail-dialog-light.png`, `03-settings-plugins-skills-tab-light.png`, `04-skills-empty-light.png`
  - `build/replica/plugins-inspect/add-mcp-final/01-settings-add-menu-light.png`, `02-add-mcp-stdio-light.png`, `03-add-mcp-http-light.png`
  - `docs/desktop-ui/captures/plugins-page-2026-10-08/{list,empty,detail}-{light,dark}-1440x900.png` & `list-light-600x800.png`
