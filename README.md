# JM 手机轻量版（JM Lite · Android）

![JM Lite v2.0.8 预览](docs/preview/v2.0.8-preview.png)

> 纯原生 Kotlin + Jetpack Compose 的 JM 漫画搜索 / 阅读 / 下载客户端。
> **轻量版只保留「首页搜索 + 书架 + 设置」三 Tab**，与完整版 `Android-JM`（`com.example.jmcomicreader`，7.x）是两个独立工程。
> **当前版本：2.0.8（versionCode 208）**，版本号以 `app/build.gradle.kts` 为唯一真源。

**v2.0.8 变阻器导航**：48dp 悬浮玻璃胶囊 + 1:1 跟手滑块，松手自动吸附；四套彩色玻璃风格可在设置切换，长按导航循环。[Release 下载](https://github.com/chenxi101w/JM-Lite-Android/releases/tag/v2.0.8)

---

## ✨ 功能

| 模块 | 内容 |
|---|---|
| 首页（搜索） | 关键词 / 作者 / 标签 / JM 号搜索；分类快捷 chips；排序（最新 / 最多喜欢 / 总排名 / 月榜 / 周榜）；搜索历史一键回填；分页加载；一键回顶 |
| 详情 | 竖版封面、标题、JM 号 chip（点击复制）、简介收起/展开、章节列表、开始/继续阅读 |
| 书架 | 本地已下载漫画、阅读进度、收藏状态、列数设置（自适应 / 2 / 3 / 4）、搜索与筛选 |
| 下载 | 整本下载、并发数设置、任务进度 / 重试 / 清理；入口在首页标题行右侧（v1.32.0 起移除悬浮球） |
| 外观 | 5 套色板（冷白极简为默认 / 暮紫 / 墨夜 / 纸感 / 霓虹）、亮暗/跟随系统、定时夜间、自定义 App 图标 |
| 设置 | 书架 / 搜索 / 阅读 / 下载 / 关于 分组；结果屏蔽（已下载、已看完）、沉浸阅读、读完自动标记、缓存与数据占用 |
| 网络容灾 | 自动拉取线路配置、多线路随机 + 失败切换、TLS 坏线路跳过；封面 CDN 多候选 |

---

## 🧱 技术栈

| 项 | 值 |
|---|---|
| 语言 / UI | Kotlin + Jetpack Compose（BOM 2024.10.01）+ Material 3 |
| 架构 | MVVM（ViewModel + StateFlow）+ Repository |
| 本地存储 | Room 2.8.5（KSP） |
| 网络 | OkHttp 4.12.0 + 自建 `JmApiClient`（签名 + AES 响应解密 + 线路容灾） |
| 图片 | Coil 2.6.0 + 自绘解码（图片混淆还原） |
| 构建 | AGP 9.3.0 · Gradle 9.7.1 · JDK 17 目标（本机用 Android Studio 自带 JBR） |
| SDK | minSdk 24 / targetSdk 34 / 仅 arm64-v8a |
| Python | **无**。v1.4.0 起移除 Chaquopy，全部走原生接口 |

---

## 📂 项目结构

```
app/src/main/java/com/example/jmcomicreader/   ← 物理目录沿用旧名，包名为 com.example.jmreader
├─ data/
│  ├─ api/          JmApiClient（搜索 / 详情 / 章节 / 分类 / 图片）/ 签名解密 / 线路发现
│  ├─ image/        图片解码还原、整本下载器
│  ├─ local/        Room 实体 / DAO / AppDatabase
│  ├─ mapper/       JSON ⇄ 领域模型
│  ├─ repository/   BookLibrary（在线抓取唯一入口）、下载、配置、过滤、同步
│  └─ log/          下载事件日志
├─ ui/
│  ├─ 根              MainScaffold（悬浮底栏）/ Navigation / VM 工厂 / UiState
│  ├─ components/    ComicCard/Grid、JmChip、StateViews、BackToTopButton、AuroraHero、PrettyLoader
│  ├─ search/        首页（原搜索页）
│  ├─ detail/ library/ downloads/ reader/ settings/ splash/ theme/
└─ util/
docs/    项目档案（ARCHITECTURE / TASKS / 交接 / CHANGELOG / 升级日志 / 方案 / 需求）
tools/   ui-tuner/  电脑端 UI 调参器（静态模拟 + 导出 JSON）
```

> ⚠️ 物理目录是 `com/example/jmcomicreader/`，但源码包名统一 `com.example.jmreader` —— 历史遗留，跨项目搬代码时极易混。

---

## 🚀 构建

前置：Android Studio 2026.1.x（AGP 9.3 兼容）+ 已安装 Android SDK，本机 JDK 使用 `D:\App\Code\Android\jbr`。

```bat
:: 双击 build_debug.bat，或：
set JAVA_HOME=D:\App\Code\Android\jbr
gradlew.bat :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。

**注意**

- 工程位于中文路径，AGP 9.x 默认拒绝构建；`gradle.properties` 已加 `android.overridePathCheck=true`。
- **不要加 `--offline`**：当前 Gradle/AGP 组合下离线模式会卡在 foojay 插件解析。
- release 复用 debug 签名（仅便于本地装机验证），正式发布需替换为自己的 keystore。

---

## UI 改版流程（2026-10-22 起强制）

1. **静态预览**：先出 HTML/图片看布局与配色，你确认方向；
2. **可交互模拟**：`tools/ui-tuner/启动调参器.bat`，拖位置、改尺寸、模拟收起导航/搜索，导出 JSON；
3. **真机安装**：前两步确认后才改 Compose、编译、装机。

规则真源：`docs/ARCHITECTURE.md` §4 第 11 条；说明：[电脑端 UI 模拟与调参](docs/方案/20261022_电脑端UI模拟与调参.md)。

---

## 与完整版（Android-JM）的差异

- 只要「搜索 / 详情 / 阅读 / 下载 / 书架 / 设置」，**不做**推荐流、订阅作者、标签库、同义词、黑名单管理、分类首页。
- 分类接口 `JmApiClient.categoriesFilter()` 已实现，但**尚未接 UI**：搜索页的分类 chips 目前只是关键词快捷入口；独立分类宫格页未做。
- 数据全部存于 App 私有目录，卸载即清。

---

## ⚠️ 免责声明

本项目仅用于**个人本地漫画阅读与管理**，不提供任何漫画内容存储与分发。请遵守所在地区法律法规及目标网站使用条款。
