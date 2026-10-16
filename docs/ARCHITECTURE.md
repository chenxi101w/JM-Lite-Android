# ARCHITECTURE.md 项目架构文档

> 目录职责 / 依赖 / 业务流程 / **项目专属约束**。
> ⭐ **本文件「项目专属约束」节是项目规则的唯一真源** —— 别处（记忆.md / AGENTS.md）只给指针，不复制内容。
> 最后更新：2026-10-16

## 1. 项目定位与技术栈

| 项 | 值 |
|---|---|
| 类型 | `android-native`（Kotlin / Compose，**无** Python 桥接） |
| 包名 | `com.example.jmreader`（**注意：源码包名与物理目录 `jmcomicreader/` 不一致** —— 跨项目搬代码极易混） |
| minSdk / targetSdk | 24 / 见 `app/build.gradle.kts` |
| 版本真源 | **`app/build.gradle.kts` 的 `versionCode` / `versionName`**（`versionCode` 是发布必需的单调整数，没法用三段号替代） |
| 构建 | `JAVA_HOME=D:\code\APP\Studio\jbr` + `./gradlew assembleDebug --offline` |

**主要依赖**：Compose + Material 3 + `navigation-compose` · OkHttp（自建 `JmApiClient`，签名 + 响应解密）· Room · Coil/自绘解码。**无 Chaquopy**（v1.4.0 起移除，故 no `app/src/main/python/`）。

## 2. 文件目录架构

```
app/src/main/java/com/example/jmcomicreader/
├── data/                    数据层
│   ├── api/        (3)      JmApiClient（网络 + 签名 + 解密）、协议封装
│   ├── image/      (2)      图片解码与缓存
│   ├── local/      (2)      Room 数据库、DAO
│   ├── mapper/     (1)      网络模型 → 领域模型
│   └── repository/ (7)      BookLibrary（在线抓取唯一入口）、下载、收藏、书架等
├── ui/                      界面层
│   ├── (5)                  MainScaffold（底栏 + 嵌套滚动）· Navigation · JmUiState · VM 工厂
│   ├── components/ (3)      ComicCard/Grid · AuroraHero · PrettyLoader
│   ├── detail/     (2)      详情页
│   ├── discover/   (1)      发现/推荐
│   ├── downloads/  (2)      下载管理
│   ├── library/    (2)      书架
│   ├── reader/     (2)      阅读器（含阅读器纯逻辑）
│   ├── search/     (2)      首页（原搜索页）+ SearchViewModel
│   ├── settings/   (3)      设置（分组页 + VM）
│   └── theme/      (2)      Theme.kt（4 套色板）· ThemeState
├── util/           (5)      工具
└── docs/                    项目文档（本目录）
```
> 各包职责以「一眼看得清」为准；**深入细节读代码，本文件不重复**。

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
| 8 | **搜索结果排序枚举**：月/周排名 = **`order=mv` + `time=m/w`**，**不是**独立 order 值 | 写错会搜不出东西；且 `BookLibrary` 有**非 `mr` 排序拿不到结果自动回落**的兜底 |
| 9 | 包名 `jmreader` 与物理目录 `jmcomicreader/` **不一致** | 跨项目搬代码极易混 |
| 10 | `.gradle_home` 若在项目内**必须 gitignore** | 曾误提交 111MB pack |

## 5. 参考（不重复正文）

| 想了解 | 看 |
|---|---|
| 项目定位 / 边界 / 迭代方向 | `project_overview.md` |
| 版本历史 | `CHANGELOG.md` + `升级日志/` |
| 当前任务状态 | `TASKS.md` |
| 项目经验（接口语义 / 实测参数） | `记忆.md` |
| 当前进度与未验证项 | `交接.md` |
| 设计方案与调研 | `方案/` · `重构方案/` · `需求/` |
