# GStoreCN

**面向无内置 GMS 的 AOSP 设备的应用商店（简体中文增强分支）**

**GStoreCN** 是基于开源项目 [GStore](https://github.com/GStore0/GStore) 开发的分支版本，专为未内置 Google 移动服务（GMS）且未 Root 的 AOSP 设备（如车机、定制 Android 系统等）打造。通过内置的自动 microG 兼容修补与 Morphe 补丁能力，帮助原本依赖 Google Play 服务的 Android 应用在无内置 GMS 环境下运行；同时针对中文用户新增完整的简体中文界面及多格式本地安装包（APK / XAPK / APKS / APKM）自动修补安装功能。

[下载最新版本](https://github.com/GStore0/GStore/releases) · [反馈问题](https://github.com/GStore0/GStore/issues) · [查看源码](https://github.com/GStore0/GStore)

> **版权与分支说明**：本项目的上游 [GStore](https://github.com/GStore0/GStore) 基于 **[Aurora Store](https://gitlab.com/AuroraOSS/AuroraStore)**（GitHub 镜像：[whyorean/AuroraStore](https://github.com/whyorean/AuroraStore)）分叉而来，原作者版权归 Aurora OSS、The Calyx Institute 及各位贡献者所有，采用 **GPL-3.0-or-later** 开源协议发布。
> 本项目经过修改并重命名为 **GStoreCN**，与 Aurora OSS 官方无隶属或背书关系。修改详情请见 [NOTICE](NOTICE)，协议全文请见 [LICENSE](LICENSE)。

---

## 本分支（GStoreCN）新增特性

- **完整简体中文界面**：覆盖应用设置、更新、详情、下载管理、伪装配置、修补进度提示等全部界面文案（Android 13+ 支持在系统及应用内切换语言，Android 12 及以下跟随系统语言自动显示）。
- **本地安装包安装与自动修补**：原生支持 `.apk`、`.xapk`、`.apks`、`.apkm` 本地解析与安装，默认在安装前自动完成 microG 兼容修补及 Morphe 补丁处理。
- **系统「打开方式」与「分享」关联**：支持直接在文件管理器、浏览器或聊天软件中点击或分享 `.apk` / `.xapk` / `.apks` / `.apkm` 文件拉起 GStoreCN，即使处于离线状态也可正常预览、修补并安装。

---

## 加入上游 Telegram 社区

获取最新动态、发布通知或交流使用问题，可加入上游社区频道与群组：

- **[Telegram 频道](https://t.me/GStore000)** — 版本发布与更新公告。
- **[Telegram 交流群](https://t.me/GSrore000_chat)** — 问题咨询、讨论与社区支持。

---

## 项目简介

许多 Android 设备（如车载信息娱乐主机、平板、定制 ROM 等）基于 AOSP 构建，但并未预装 Google 移动服务（GMS），导致部分应用无法启动或核心功能受限。

GStoreCN 通过将开源应用商店、自动兼容层修补与适配版 microG 组件结合，为以下场景提供免 Root 解决方案：

- 未 Root 的 AOSP Android 设备。
- 未内置 Google 移动服务的设备。
- 定制 Android 系统与 Android 车机（上游最初在比亚迪 DiLink 车机开发测试，但不限于比亚迪设备）。
- 不希望修改系统分区即可安装并运行常见应用的用户。
- 配合兼容版 microG 使用的设备。

## 核心功能

- **应用浏览与下载**：搜索并从 Play 商店获取应用与更新。
- **自动 microG 兼容修补**：在设备端直接为支持的应用注入 microG 兼容补丁并重签名。
- **免 Root 运行**：无需 Root 权限即可完成商店下载、本地包解析、修补与安装。
- **microG 环境检测与引导**：自动检测兼容的 microG / GmsCore 环境并在需要时引导安装。
- **原生库修补**：支持对包含原生库的安装流程进行兼容处理。
- **多种安装器后端**：支持 Session（会话）、Shizuku、Root、AppManager 等多种安装方式。

> 注：兼容修补仅在受支持的应用与场景下生效，并非所有依赖 Google 服务的应用都能通过修补正常运行。

---

## 本地安装功能使用说明

GStoreCN 支持直接安装设备本地存储的第三方安装包，并在安装前自动执行与商店下载一致的修补流程。

### 1. 支持的文件格式

| 格式 | 说明 |
| :--- | :--- |
| **`.apk`** | 标准单个 Android 安装包 |
| **`.xapk`** | 含 `manifest.json`、Split APKs 与可选 `.obb` 数据包的归档格式 |
| **`.apks`** | 多拆分 APK 归档包（兼容 SAI / BundleTool / GStore 导出格式，含 OBB） |
| **`.apkm`** | APKMirror 标准 ZIP 拆分包（**注**：不支持早期非 ZIP 结构的加密版 `.apkm`） |

### 2. 打开方式（两种入口）

1. **应用内入口**：打开 GStoreCN，切换至底部 **「更新」**（Updates）页面，点击顶部固定操作栏中的 **「安装本地包」** 按钮，从系统文件选择器中选取 `.apk` / `.xapk` / `.apks` / `.apkm` 文件。
2. **外部文件关联入口**：在系统文件管理器、浏览器下载列表或聊天应用中，点击安装包选择 **「用 GStoreCN 打开」**，或通过 **「分享」** 发送至 GStoreCN，应用将直接跳转至「更新」页并自动开始解析该安装包（**支持离线操作，无需联网**）。

### 3. 预览、自动修补与安装流程

1. **信息预览**：解析完成后弹出确认面板，展示应用图标、包名、格式徽章、版本号与当前已安装版本对比（全新安装 / 升级 / 覆盖 / 降级）。
2. **拆分包智能预选（XAPK / APKS / APKM）**：
   - 自动识别基础包（Base APK）并根据当前设备的 CPU 架构（ABI）、屏幕密度（DPI）及系统语言预勾选匹配的拆分包，避免因写入冲突架构导致安装失败。
   - 如有需要，可点击展开 **「拆分 APK」** 列表手动调整勾选的模块（基础 APK 为必选）。
   - 若压缩包内含 `.obb` 扩展数据包，安装时会自动部署至 `Android/obb/<包名>/`（需授予存储管理权限）。
3. **自动修补开关**：
   - 确认面板默认开启 **「安装前自动修补」**，点击 **「修补并安装」** 后将弹出实时修补进度弹窗，依次执行 GStore microG 兼容修补、Morphe 补丁（若已在设置中开启且应用受支持）以及重新签名。
   - 若检测到本地包为 **GStoreCN 自身安装包** 或 **已经包含 GStore 补丁**，会自动跳过或默认关闭重复修补。
   - 若自动修补失败（例如离线无法获取 Morphe 补丁或应用版本不兼容），可在错误弹窗中选择 **「不修补直接安装」** 以原包方式继续安装。
4. **安装器后端**：
   - 复用 **设置 → 安装 → 安装模式** 中所选的安装器（Session / Shizuku / Root / AppManager / microG）。
   - 若当前选择的是「原生安装器（Native）」且待安装文件为拆分包，会自动切换为「会话安装器（Session）」以完成多 APK 安装。

### 4. 注意事项

- **签名冲突提示**：自动修补会使用 GStore 的签名密钥重新签名。如果设备上**已安装未修补的原版应用**，直接覆盖安装可能会因签名不一致失败；预览面板会对此给出提示，建议先卸载原版后再进行修补安装。
- **权限要求**：首次安装需授予「允许安装未知来源应用」权限；安装含 OBB 的 XAPK / APKS 时还需授予「所有文件访问」权限。

---

## 快速开始（商店功能）

### 运行环境要求

- 运行基于 AOSP 的 Android 操作系统（无需预装 GMS）。
- 用于下载应用与补丁组件的可用网络连接（纯本地安装可离线使用）。
- 已授予未知来源应用安装权限。
- 对于依赖 Google 服务的应用，需安装与本应用兼容的 microG 组件。

### 初次使用步骤

1. 从 [Releases 页面](https://github.com/GStore0/GStore/releases) 下载并安装最新的 APK。
2. 打开 **GStoreCN** 并完成初始化引导与权限授权。
3. 选择匿名登录或登录兼容账号。
4. 搜索需要的应用并点击下载，或在「更新」页使用本地安装功能。
5. 如系统提示缺少兼容的 microG 组件，请按引导安装对应的 microG 套件。
6. 若设备系统限制后台运行，请在系统设置中为 microG 组件开启后台启动与自启动权限。

**重要提示**：请勿同时混装多套相互冲突的 Google Play 服务或 microG 实现。如果设备中已有其他版本的 GMS / microG，请先解决包名或签名冲突。

---

## 实测兼容应用参考

以下应用曾在上游开发环境中测试或有用户反馈可运行，实际表现因设备型号、Android 版本与应用版本而异：

| 应用 | 兼容性说明 |
| :--- | :--- |
| Google Maps | 基础功能通常可正常使用 |
| Google Search | 视所安装版本与服务状态而定 |
| Google Gemini | 取决于账号、设备环境与服务兼容性 |
| Google News | 视所安装版本而定 |
| Gmail | 登录与同步表现因环境而异 |
| YouTube | 部分版本需要配合 Morphe 补丁 |
| YouTube Music | 部分版本需要配合 Morphe 补丁 |

此列表仅供参考，不构成在所有 AOSP 设备上均可正常工作的保证；应用更新后也可能会失去兼容性。

---

## 已知限制

GStoreCN 无法保证所有应用在所有设备上都能正常运行，常见限制包括：

- 强依赖 Play Integrity 或设备认证的应用（比如ChatGPT）。
- 依赖 Google 专有闭源服务的应用。
- 原生层（Native）自行校验服务包名或签名的应用。
- 受 DRM 保护且强依赖特定 Widevine 级别的内容。
- Google 账号风控或登录限制。
- 受定制系统后台策略影响的推送通知与后台保活。
- 缺失的 Android 系统框架特性或厂商专属服务（例如部分专为 Android Automotive OS 设计的车载应用会依赖标准 AOSP 中不存在的车控服务）。

---

## 隐私与安全

GStoreCN 为开源软件，欢迎通过代码仓库审查源码或提交安全问题。请留意：

- 通过商店下载或本地安装的第三方应用均由其各自开发者维护，请仅安装来源可信的应用。
- 兼容修补与重签名会改动安装包结构及签名信息，可能影响应用行为。
- 授予权限前请仔细核对应用所需的系统权限。
- GStoreCN 不对第三方应用的安全性、可用性或持续兼容性做任何担保。

---

## 致谢

本项目基于以下优秀开源项目构建：

- [GStore](https://github.com/GStore0/GStore) — 上游免 Root microG 兼容修补分支。
- [Aurora Store](https://github.com/whyorean/AuroraStore) — 原始开源 Google Play 客户端项目。
- [ARSCLib](https://github.com/REAndroid/ARSCLib) — Android 资源与清单解析修改库。
- [AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) — Android 隐藏 API 访问支持。
- [microG](https://github.com/microg) — Google 移动服务的开源实现。
- [MorpheApp](https://github.com/MorpheApp) — Android 应用模块化补丁工具。
- [And64InlineHook](https://github.com/rprop/and64inlinehook) — 轻量级 ARMv8 C/C++ 内联 Hook 库。

---

## 开源协议与免责声明

本项目遵循 **GPL-3.0-or-later** 协议开源，详见仓库中的 [LICENSE](LICENSE) 与 [LICENSES](LICENSES) 目录及各第三方组件声明。

GStoreCN 为社区独立维护的开源项目，与 Google、Google Play、microG 及任何第三方应用开发商均无任何隶属、合作或赞助关系。所有商标与应用名称均归其各自所有者所有。使用本软件产生的任何风险均由使用者自行承担，开发者不对特定应用、服务或兼容修补在具体设备上的可用性提供任何担保。
