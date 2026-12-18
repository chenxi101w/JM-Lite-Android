# ARCHITECTURE.md 项目架构文档

> 目录职责 / 依赖 / 业务流程 / **项目专属约束**。
> ⭐ **本文件「项目专属约束」节是项目规则的唯一真源** —— 别处（记忆.md / AGENTS.md）只给指针，不复制内容。
> 最后更新：2026-11-22（对齐 v2.5.4 / versionCode 237；构建命令 / 排序参数 / 组件清单）

## 1. 项目定位与技术栈

| 项 | 值 |
|---|---|
| 类型 | `android-native`（Kotlin / Compose，**无** Python 桥接） |
| 包名 | `com.example.jmreader`（**注意：源码包名与物理目录 `jmcomicreader/` 不一致** —— 跨项目搬代码极易混） |
| minSdk / targetSdk | 24 / 见 `app/build.gradle.kts` |
| 版本真源 | **`app/build.gradle.kts` 的 `versionCode` / `versionName`**（`versionCode` 是发布必需的单调整数，没法用三段号替代） |
| 构建 | `JAVA_HOME=D:\App\Code\Android\jbr` + `./gradlew assembleDebug`（**不要 `--offline`**；中文路径已加 `android.overridePathCheck=true`） |

**主要依赖**：Compose + Material 3 + `navigation-compose` · OkHttp（自建 `JmApiClient`，签名 + 响应解密）· Room · Coil/自绘解码。**无 Chaquopy**（v1.4.0 起移除，故 no `app/src/main/python/`）。

## 2. 文件目录架构

```
app/src/main/java/com/example/jmcomicreader/
├── data/                    数据层
│   ├── api/        (3)      JmApiClient（网络 + 签名 + 解密）、协议封装
│   ├── image/      (2)      图片解码与缓存
│   ├── local/      (2)      Room 数据库、DAO
│   ├── mapper/     (1)      网络模型 → 领域模型
│   ├── repository/ (7)      BookLibrary（在线抓取唯一入口）、下载、配置、过滤、同步等
│   └── log/        (1)      下载事件日志
├── ui/                      界面层
│   ├── (5)                  MainScaffold（底栏 + 嵌套滚动）· Navigation · JmUiState · VM 工厂
│   ├── components/ (6)      ComicCard/Grid · JmChip · StateViews · BackToTopButton · AuroraHero · PrettyLoader
│   ├── detail/     (2)      详情页
│   ├── discover/   (1)      发现页（= 首页搜索）
│   ├── downloads/  (2)      下载管理
│   ├── library/    (2)      书架
│   ├── reader/     (2)      阅读器（含阅读器纯逻辑）
│   ├── search/     (2)      首页（原搜索页）+ SearchViewModel
│   ├── settings/   (3)      设置（分组页 + VM）
│   └── theme/      (3)      Theme.kt（5 套色板）· JmMotion · ThemeState
├── util/           (4)      工具（图标切换 / Coil key / 格式化 / 调试日志）
└── docs/                    项目文档（本目录）
```
> 各包职责以「一眼看得清」为准；**深入细节读代码，本文件不重复**。
>
> `tools/ui-tuner/` 是**电脑端静态模拟/调参工具**（纯 HTML），不参与 APK 构建；UI 改版必须先在这里出预览/调参（见 §4-11）。

## 3. 核心业务流程

| 流程 | 关键路径 |
|---|---|
| **搜索/浏览** | `search/SearchScreen` → `SearchViewModel` → `BookLibrary.search()` → `JmApiClient.search()` |
| **详情 → 阅读** | `detail/` → `JmApiClient.albumDetail/albumChapters` → `reader/` |
| **下载** | `downloads/` + `data/repository/` 下载器（含速度采样与 JSONL 日志） |
| **本地书架** | Room（`data/local/`）→ `library/` |
| **界面骨架** | `MainScaffold` 统一承载**悬浮底栏**与嵌套滚动；各页不自建底栏 |

## 4. ⭐ 项目专属约束（**规则唯一真源**）

> 这些是踩过坑换来的**不变量**。改之前先读「为什么」。

| # | 约束 | 为什么（踩过的坑） |
|---|---|---|
| 1 | **底栏收放 = 整条平移滑出屏幕**，**禁止改变高度** | v1.27.0 用 `height(52dp × expand)` + `clipToBounds`，把栏**连点击区一起压成 0** → 用户："把导航栏搞小的点不了" |
| 2 | **底栏是悬浮覆盖层，不占 `Scaffold.bottomBar` 槽位** | 槽位高度一变，Scaffold 会连带改 content padding → 内容跳动 |
| 3 | **`Box` / `Row` 里的 `LazyRow` 必须显式给 `height`** | 不给会被量满并**盖住兄弟节点、吃掉点击**（v1.27.0 搜索框点不了即此因） |
| 4 | **顶部搜索栏的收放可以用高度动画，底栏不行** | 搜索栏下方网格是 `weight(1f)` 会自动填满，不存在"点击区被压 0 却停在原位"的问题 |
| 5 | 栏收放**只认方向 + 累积阈值（6px）**，不跟手 | 单帧判定太灵敏，手一抖就收起，用户以为坏了 |
| 6 | **`LaunchedEffect(currentRoute)` 里复位底栏/顶栏为可见** | 否则切页后停在收起态 |
| 7 | Tab 切换用 `EnterTransition.None`；仅 `DETAIL` 覆盖横滑 | 默认转场又慢又糊（700ms 纯淡入淡出）；Tab 要"零延迟"感 |
| 8 | **排序参数名是 `o` + `t`**（不是 `order` / `time`）；分类接口用复合 `o=mv_m` / `mv_w`；月/周排名**不是**独立 order 值。枚举：`o` = mr / tf / mv，`t` = a / w / m | v1.28.1 及之前发 `order=`/`time=` 被服务端静默忽略，排序一直不生效（v1.29.0 修正）；`BookLibrary` 对非 `mr` 仍保留「拿不到结果回落 mr」兜底 |
| 9 | 包名 `jmreader` 与物理目录 `jmcomicreader/` **不一致** | 跨项目搬代码极易混 |
| 10 | `.gradle_home` 若在项目内**必须 gitignore** | 曾误提交 111MB pack |
| 11 | **UI 改版三阶段门禁**：先出静态预览（HTML/图）→ 确认后做可交互模拟（`tools/ui-tuner`）→ 再改 Compose / 装机。跳过前两步直接改代码或装机 = 违规 | 2026-10-22 实测：没预览直接改 Compose，出现裁切、收放方向反、布局跑偏，前后返工 4 版；预览/模拟都在电脑上，改一版只要几秒。详见 `docs/方案/20261022_电脑端UI模拟与调参.md` |

## 5. 参考（不重复正文）

| 想了解 | 看 |
|---|---|
| 项目定位 / 边界 / 迭代方向 | `project_overview.md` |
| 版本历史 | `CHANGELOG.md` + `升级日志/` |
| 当前任务状态 | `TASKS.md` |
| 项目经验（接口语义 / 实测参数） | `记忆.md` |
| 当前进度与未验证项 | `交接.md` |
| **UI 改版流程 / 电脑端预览与调参** | `方案/20261022_电脑端UI模拟与调参.md` · `tools/ui-tuner/` |
| 设计方案与调研 | `方案/` · `重构方案/` · `需求/` |
