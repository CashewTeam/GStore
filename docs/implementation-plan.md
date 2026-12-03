# GStore Fork 功能改造实施计划（双 Commit 方案）

本计划面向当前仓库（`com.kangrio.gstore`，基于 Aurora Store 4.8.5 Fork，集成 Morphe / microG 本地修补），将改造拆分为**两个独立、可单独编译与回滚的 Commit**：

- **Commit 1**：`feat(i18n): add Simplified Chinese (zh-rCN) localization and extract hardcoded strings`
- **Commit 2**：`feat(updates): add local APK/XAPK/APKS/APKM installer with auto-patching`

---

## 需求与约定汇总

| 项目 | 约定 |
| :--- | :--- |
| **Commit 1** | `feat(i18n): add Simplified Chinese (zh-rCN) localization and extract hardcoded strings` |
| **Commit 2** | `feat(updates): add local APK/XAPK/APKS/APKM installer with auto-patching` |
| **简体中文切换** | 新增 `app/src/main/res/values-zh-rCN/strings.xml`；Android 13+ 复用现有 `LocaleManager` 与 `generateLocaleConfig = true`；**Android 12 及以下不做应用内手动切语言**，跟随系统语言自动生效 |
| **本地安装格式** | 支持 `.apk`、`.xapk`、`.apks`、`.apkm`（含 Split APK 与 OBB） |
| **入口位置** | **Updates 页面顶部固定带文字按钮栏**（无论有更新、加载中还是无更新空态均可见） |
| **自动修补** | 默认开启，完整复用 `Patcher`（阶段 1 microG/GMSCore 兼容修补 + 阶段 2 Morphe 补丁）与 `PatchProgressDialog` 进度弹窗 |
| **安装器复用** | 复用现有全部 7 种安装器（Session / Root / Shizuku / AM / Services / MicroG / Native，拆分包时 Native 自动回退 Session） |

---

## Commit 1：UI 简体中文支持

### 1. 实施步骤

1. **恢复 Git 历史中的基础简体中文译文**
   - 从提交 `dd3edb932f64fbea8a6000c631e87183e8b650db` 提取原 Aurora Store 的 100% Weblate 简体中文资源，生成 `app/src/main/res/values-zh-rCN/strings.xml`（可直接复用 **615 / 660** 条可翻译条目）。
   - 清理 4 条当前 `app/src/main/res/values/strings.xml` 中已移除的旧 key，避免 Lint 触发 `ExtraTranslation` 告警。
   - 统一将译文中的旧品牌称谓 `Aurora Store` / `Aurora 商店` 替换为 `GStore`（保留 `Aurora 服务`、`Aurora OSS` 致谢类原文不动，例如 `pref_install_mode_services`、`services_installer_desc`、`installer_service_*`、`about_big_thanks_summary`）。

2. **补译当前 `app/src/main/res/values/strings.xml` 新增的 45 条文案**
   - **语言设置（8 条）**：`title_languages`、`language_selected`、`language_primary`、`language_secondary`、`language_add`、`language_remove`、`language_search_hint`、`language_no_results`
   - **关于与 Morphe（7 条）**：`about_github`、`about_github_summary`、`about_kofi`、`about_kofi_summary`、`about_big_thanks`、`about_big_thanks_summary`、`title_morphe`
   - **更新权限警告与多选（11 条）**：`pref_updates_warn_permissions`、`pref_updates_warn_permissions_desc`、`permission_warning_title`、`permission_warning_desc`、`permission_required`、`permission_new`、`permission_group_google`、`permission_group_system`、`permission_group_other`、`updates_skipped_new_permissions`（`<plurals>`，中文仅需 `quantity="other"`）、`installed_selected`（`<plurals>`）
   - **App Links（3 条）**：`app_links_owned_title`、`app_links_owned_desc`、`app_links_owned_open`
   - **登录 / 下载 / 详情 / Toast（16 条）**：`action_continue`、`action_unfavourite`、`authentication_required_update_check`、`details_play_listing`、`details_top_chart`、`download_signing_key_rotated`、`download_version_unavailable`、`google_login_timeout`、`installer_status_aborted`、`pref_ui_appearance`、`review_developer_reply`、`session_rejected`、`toast_beta_failed`、`toast_beta_left`、`toast_spoof_device_invalid`、`toast_spoof_import_invalid`
   - 严格校对所有 `%1$s` / `%1$d` 格式化占位符序号与 XML 转义字符。

3. **抽离 GStore Fork 引入的硬编码英文**
   在 `app/src/main/res/values/strings.xml` 新增对应英文资源，并在 `app/src/main/res/values-zh-rCN/strings.xml` 补齐简体中文翻译，替换以下文件中的字面量：
   - `app/src/main/java/com/kangrio/gstore/compose/ui/preferences/SettingsScreen.kt`：`"Implement official moprhe patches if available eg: Youtube"`（同步修正 `moprhe` 拼写）、`"Force update"`、`"Make all apps force to update"`
   - `app/src/main/java/com/kangrio/gstore/patch/compose/composable/InstallActionDialog.kt`：`"Accept?"`、`"This app will be modified to add MicroG compatibility."`、`"Cancel"`（复用 `R.string.action_cancel`）、`"Accept"`、`"Always"`
   - `app/src/main/java/com/kangrio/gstore/patch/compose/composable/PatchProgressDialog.kt`：`"Failed"`、`"Complete"`、`"Preparing"`、`"Patching failed"`、`"Patching complete"`、`"Patching..."`
   - `app/src/main/java/com/kangrio/gstore/patch/compose/composable/WelcomeDialog.kt`：`"Welcome to GStore"`、`"Don't show this again"`、`"Got it, continue"`（远端 `welcome.json` HTML 正文保持原逻辑）

4. **多语言配置核查（无需改动）**
   - `app/build.gradle.kts` 已开启 `androidResources { generateLocaleConfig = true }`。
   - `app/src/main/res/resources.properties` 已配置 `unqualifiedResLocale=en-US`。
   - `app/src/main/java/com/kangrio/gstore/viewmodel/preferences/LanguageViewModel.kt` 在 Android 13+ 自动通过 `LocaleManager.applicationLocales` 生效；Android 12 及以下随系统语言自动切换。

### 2. Commit 1 文件清单

- **新增**：
  - `app/src/main/res/values-zh-rCN/strings.xml`
- **修改**：
  - `app/src/main/res/values/strings.xml`
  - `app/src/main/java/com/kangrio/gstore/compose/ui/preferences/SettingsScreen.kt`
  - `app/src/main/java/com/kangrio/gstore/patch/compose/composable/InstallActionDialog.kt`
  - `app/src/main/java/com/kangrio/gstore/patch/compose/composable/PatchProgressDialog.kt`
  - `app/src/main/java/com/kangrio/gstore/patch/compose/composable/WelcomeDialog.kt`

### 3. Commit 1 验证标准

- 校验 `app/src/main/res/values/strings.xml` 与 `app/src/main/res/values-zh-rCN/strings.xml` 的可翻译 key、`<plurals>` 与格式化占位符 100% 一致，无遗漏与冗余。
- 运行 `./gradlew :app:compileVanillaDebugKotlin :app:mergeVanillaDebugResources :app:ktlintCheck` 全部通过，且生成的 `locale_config.xml` 包含 `zh-CN`。

---

## Commit 2：Updates 页本地安装（APK / XAPK / APKS / APKM）与自动修补

### 1. 整体流程

```text
Updates 页顶部带文字按钮（「安装本地安装包」）
  ↓
SAF OpenDocument("*/*") 选择本地文件
  ↓
LocalPackageParser（Dispatchers.IO）解压到隔离目录：
  cacheDir/LocalInstall/<uuid>/
    ├── raw_apks/   （全部解压出的 APK）
    ├── obb/        （可选 OBB 文件）
    └── meta/       （icon.png / manifest.json / info.json）
  ↓
弹出 LocalInstallSheet 预览确认
  （应用信息、版本对比、Split 勾选、默认开启的「自动修补」开关、签名冲突预警）
  ↓ 用户点击「修补并安装」/「安装」
权限检查（INSTALL_UNKNOWN_APPS；若有 OBB 再检查 STORAGE_MANAGER）
  ↓
将最终勾选的 Base + Splits 整理到纯净目录 cacheDir/LocalInstall/<uuid>/apks/
  ↓
若开启自动修补且非 GStore 自身、未修补过：
  在互斥锁内执行 Patcher(context, pkg, apks, versionCode).startWithReplace()
  （UpdatesScreen 顶层挂载的 PatchProgressDialog 同步显示修补进度与日志）
  ↓
若有 OBB：复制到 PathUtil.getObbDownloadDir(packageName)
  ↓
调用 AppInstaller.installLocal(download, finalApks)
  （复用 Session / Root / Shizuku / AM / Services / MicroG；拆分包时 Native 自动回退 Session）
  ↓
监听 InstallerEvent.Installed / Failed 提示结果并清理 LocalInstall/<uuid>/
```

### 2. 分模块设计

#### (1) 路径与现有安装器低侵入复用
- `app/src/main/java/com/kangrio/gstore/util/PathUtil.kt`
  - 新增 `getLocalInstallRootDir(context)`（`cacheDir/LocalInstall`）与 `createLocalInstallSessionDir(context)`（`cacheDir/LocalInstall/<uuid>`）。
- `app/src/main/java/com/kangrio/gstore/data/installer/base/InstallerBase.kt`
  - 在伴生对象中维护线程安全映射 `localFilesOverrides: ConcurrentHashMap<String, List<File>>`（键为 `"$packageName:$versionCode"`），提供 `registerLocalFiles(...)` / `clearLocalFiles(...)`。
  - 修改 `getFiles(...)`：`sharedLibPackageName` 为空且映射命中时返回本地 APK 列表，否则走原 `PathUtil.getAppDownloadDir(...)`。
  - 优势：**7 种安装器零重复实现即可支持本地单包/拆分包，且不污染 `cacheDir/Downloads/` 与 `DownloadDao`**。
- `app/src/main/java/com/kangrio/gstore/data/installer/AppInstaller.kt`
  - 新增 `installLocal(download: Download, apkFiles: List<File>)`：当 `apkFiles.size > 1` 且当前选择 `Installer.NATIVE` 时自动回退到 `sessionInstaller` 并 Toast 提示；随后注册 `localFilesOverrides` 并调用 `install(download)`。
- `app/src/main/java/com/kangrio/gstore/AuroraApp.kt`
  - 启动时异步清理上次异常退出残留的 `cacheDir/LocalInstall/`。

#### (2) 本地包解析器（`data/installer/local/`）
- **新建 `app/src/main/java/com/kangrio/gstore/data/installer/local/LocalInstallModels.kt`**
  - 定义 `LocalPackageFormat`（`APK` / `XAPK` / `APKS` / `APKM`）、`SplitApkEntry`、`ObbEntry`、`ParsedLocalPackage`（含 `isAlreadyPatched`、`isSelfPackage`、`isMorpheSupported`、`installedVersionCode`、`installedVersionName`、`isInstalledPatched`）。
- **新建 `app/src/main/java/com/kangrio/gstore/data/installer/local/LocalPackageParser.kt`**
  - **魔数与格式校验**：从 `ContentResolver` 解析文件名后缀并读取前 4 字节校验 ZIP 魔数 `50 4B 03 04`；若 `.apkm` 非标准 ZIP（早期加密版），直接返回明确错误提示不支持。
  - **防 Zip Slip**：解压每一项前校验 `target.canonicalPath.startsWith(rootDir.canonicalPath + File.separator)`。
  - **四格式解析**：
    - `.apk`：拷贝至 `raw_apks/base.apk`，用 `PackageManager.getPackageArchiveInfo` + `ApkModule` 读取包信息与补丁标记。
    - `.xapk`：解析 `manifest.json`（包名、版本、`split_apks`、`expansions`），提取 APK / `icon.png` / OBB，并用 Base APK 的 `PackageInfo` 兜底。
    - `.apks`：提取根目录与 `splits/`、`libraries/` 下的 `.apk`（自动去重命名保证文件名唯一且以 `.apk` 结尾），并识别 `Android/obb/<pkg>/*.obb`（兼容 GStore 自身导出格式）。
    - `.apkm`：解析 `info.json` 与 `icon.png`，提取 `base.apk` 和 `split_config.*.apk`。
  - **Base 判定、补丁检测与 Split 预筛选**：
    - 使用项目内置的 `com.reandroid.apk.ApkModule`（与 `Patcher.isBaseModule` 一致）判断 Base APK；同时读取 `AndroidManifest` 的 `meta-data` 检查是否已有 `ConstantsPatch.META_DATA_PATCH_VERSION_CODE` 或 `SpoofAppComponentFactory`（防止重复修补）。
    - 结合 `Build.SUPPORTED_ABIS`、屏幕 `densityDpi` 与当前语言，自动勾选最匹配的 ABI / DPI / 语言 Split（Base 强制勾选不可取消），其余默认不选但允许用户手动切换。

#### (3) 自动修补与状态管理（`LocalInstallViewModel.kt`）
新建 `app/src/main/java/com/kangrio/gstore/viewmodel/all/LocalInstallViewModel.kt`（`@HiltViewModel`），管理 `Idle` / `Parsing` / `Preview` / `Patching` / `Installing` / `Error` 状态机，并**规避接入 `Patcher` 时的 6 个关键问题**：

1. **纯净 `apks/` 目录**：确认安装后，仅把最终选中的 `.apk` 文件放入独立的 `sessionDir/apks/` 再传给 `Patcher`，防止 `MorpheService` 与 `Patcher.createDummy()` 对 `manifest.json` / `icon.png` / 未选中 split 调用 `ApkModule.loadApkFile` 时崩溃。
2. **跳过 GStore 自身 & 防重复修补**：`pkg.isSelfPackage || pkg.isAlreadyPatched` 时默认关闭自动修补并在预览页标明原因。
3. **全局修补互斥**：与后台 `DownloadWorker` 通过轻量互斥检查避免并发覆盖全局单例 `Patcher.progressState`。
4. **Morphe 失败兜底**：在 `app/src/main/java/com/kangrio/gstore/patch/util/Patcher.kt` 的 `applyMorphePatches()` 中补齐 `if (!success) throw IllegalStateException(...)` 早退保护（避免 Morphe 修补失败后仍继续签名空文件）；在 `LocalInstallViewModel` 中捕获修补异常、关闭 `Patcher.progressState` 并允许用户退回预览页关闭修补直接安装原包。
5. **签名冲突提前预警**：借助 `PackageUtilPatch.getPatchVersionCode()` 判断设备已安装的旧版是否为未修补原版，若存在签名冲突风险，在预览页提前提示可能需要先卸载旧版。
6. **生命周期清理**：监听 `AuroraApp.events.installerEvent`，在安装完成、失败或用户取消预览时及时清理 `localFilesOverrides` 与 `sessionDir`。

#### (4) Updates 页面入口与预览弹窗
- `app/src/main/java/com/kangrio/gstore/compose/ui/updates/UpdatesScreen.kt`
  - 用 `Column(Modifier.fillMaxSize())` 包裹原有 `PullToRefreshBox`，在最顶部新增**带文字的本地安装操作栏**（Material 3 `Surface` / `ElevatedCard`，左侧标题 + `APK · XAPK · APKS · APKM` 副标题，右侧带图标与文字的 `FilledTonalButton`「安装本地包」）。
  - 注册 `rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument())` 并以 `arrayOf("*/*")` 启动文件选择器。
  - 在 `UpdatesScreen` 顶层挂载：
    - `LoadingDialog`（解析中）
    - `LocalInstallSheet`（预览确认）
    - `PatchProgressDialog(packageName, displayName)`（本地自动修补进度弹窗）
    - 错误详情弹窗（支持一键复制错误堆栈）
- **新建 `app/src/main/java/com/kangrio/gstore/compose/ui/sheets/LocalInstallSheet.kt`**
  - 风格与 `app/src/main/java/com/kangrio/gstore/compose/ui/sheets/AppUpdateSheet.kt` 保持一致：展示图标、名称、包名、格式徽章、版本对比、大小、默认开启的「自动修补」开关（含 Morphe / 已修补说明）、签名冲突提示横幅、可展开的 Split APK 勾选列表、OBB 提示，以及「取消 / 修补并安装」按钮。
- **中英文文案同步**：在 `app/src/main/res/values/strings.xml` 与 `app/src/main/res/values-zh-rCN/strings.xml` 补齐本地安装与修补提示文案。

### 3. Commit 2 文件清单

- **新增**：
  - `app/src/main/java/com/kangrio/gstore/data/installer/local/LocalInstallModels.kt`
  - `app/src/main/java/com/kangrio/gstore/data/installer/local/LocalPackageParser.kt`
  - `app/src/main/java/com/kangrio/gstore/viewmodel/all/LocalInstallViewModel.kt`
  - `app/src/main/java/com/kangrio/gstore/compose/ui/sheets/LocalInstallSheet.kt`
  - `app/src/test/java/com/kangrio/gstore/data/installer/local/LocalPackageParserTest.kt`
- **修改**：
  - `app/src/main/java/com/kangrio/gstore/util/PathUtil.kt`
  - `app/src/main/java/com/kangrio/gstore/data/installer/base/InstallerBase.kt`
  - `app/src/main/java/com/kangrio/gstore/data/installer/AppInstaller.kt`
  - `app/src/main/java/com/kangrio/gstore/patch/util/Patcher.kt`
  - `app/src/main/java/com/kangrio/gstore/AuroraApp.kt`
  - `app/src/main/java/com/kangrio/gstore/compose/ui/updates/UpdatesScreen.kt`
  - `app/src/main/res/values/strings.xml`
  - `app/src/main/res/values-zh-rCN/strings.xml`

### 4. Commit 2 验证标准

- **自动化验证**：
  - `./gradlew :app:testVanillaDebugUnitTest`（校验 ZIP 魔数、旧版非 ZIP `.apkm` 拒绝、Zip Slip 拦截、Split ABI 筛选单测通过）。
  - `./gradlew :app:compileVanillaDebugKotlin :app:assembleVanillaDebug :app:ktlintCheck` 全部通过。
- **真机验收清单**：
  - Updates 页空态与有更新态顶部均可见带文字的本地安装按钮。
  - 分别安装 `.apk`、`.xapk`（含 OBB）、`.apks`、`.apkm` 均可正常预览、弹出 `PatchProgressDialog` 完成自动修补并拉起所选安装器。
  - 安装已修补 APK 或 GStore 自身时自动跳过重复修补。
  - 安装结束或取消后 `cacheDir/LocalInstall/` 自动清理干净。

---

## 风险与检查点

- **Morphe 补丁离线/版本不兼容**：YouTube / YT Music 本地包在离线或版本不在 `MorpheApp` 支持列表时，`MorphePatcherBridge.patch()` 会失败；必须确保 `Patcher.applyMorphePatches()` 失败时及时抛错并释放 `Patcher.progressState`，提示用户在预览页关闭修补或更换兼容版本。
- **单包 vs 拆分包与 `NativeInstaller`**：`NativeInstaller` 仅支持单 APK 安装，当本地包包含多个 Split APK 时必须在 `AppInstaller.installLocal()` 中自动回退到 `SessionInstaller`。
- **与 `DownloadWorker` 的并发隔离**：本地安装与商店下载共享全局 `Patcher.progressState`，需做好互斥控制，防止并发修补导致进度窗口互相覆盖。
