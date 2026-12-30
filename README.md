> **归档说明（2026-12-30）**：本仓库已停止维护并归档，已合并至 JM 合集（私有库 `chenxi101w/JM`）。历史代码保留可查，不再更新。

# JM Lite · Android

**一个 20MB 的纯原生 JM 阅读器**：Kotlin + Jetpack Compose，无 Python 运行时、无广告、无账号。
搜索 → 阅读 → 整本下载，一条线走完；下载靠自研的**智能调速**，网络靠**线路体检**容灾。

![首页搜索](docs/screenshots/home.png)

| 详情 / 下载进度 | 下载管理 | 设置 |
|---|---|---|
| ![详情](docs/screenshots/detail.png) | ![下载管理](docs/screenshots/downloads.png) | ![设置](docs/screenshots/settings.png) |

> 截图均来自真机（V2417A，Android 15），非设计稿。

**安装**：[下载 APK](release/JM-Lite-2.2.4.apk)（19.8 MB，minSdk 24）。当前版本 **2.2.4**。

---

## 亮点

**1. 下载不是「并发设 24 就完事」，而是每次现场测**

下载开头依次把并发放到 30 / 60 / 100 各跑 4 秒，选最快的那档；之后每 2 秒采样一次吞吐，
按 AIMD（加性增、乘性减）微调。真机实测同一本书同一网络：`30 → 2.20MB/s`、`60 → 5.07MB/s`，
换一天又倒过来（`30 → 1.55`、`60 → 1.14`）—— 所以**不能写死并发值**，必须每次实测。

测不准就不认：窗口内「在飞数」没打满的档位直接判废，不拿残缺样本当结论。

**2. 会看「书有多大」再决定策略**

单章几十页和几十章上千页，优化方向是相反的。下载器拿到章节清单后回报总张数：
小书（≤220 张）直接按剩余张数起跑、跳过压测与爬坡（那 12 秒固定成本比书本身还长）；
大书才爬坡，且余量不足时不再升并发，避免「升上去就下完了」。

**3. 多本并行按「书数」调，不是按「连接数」硬堆**

同时下 3 本时全局名额被共享，调速器会优先**多开一本**而不是继续加单本连接 ——
多本各开几十条连接，比同一本堆更多连接更容易吃满带宽。

**4. 速度只有一个口径**

曾经项目里有 4 处各自算速度（下载器采样、两个 ViewModel 用轮询差值估、调速器再算一遍），
同一时刻能显示 4 个不同数字。现在统一为 `SpeedMeter`：时间戳 + 累计字节的环形样本，
**按真实经过时间**算，与轮询节奏无关。

**5. 线路会体检**

启动时并发探测所有候选线路（动态配置 ∪ 静态兜底共 6 条），按可用性 + 耗时排序，
坏线路进 10 分钟冷却。实测过其中一条在手机上 TCP 直接超时 —— 顺序写死就会一直撞它。
配置拉不到时用静态兜底池，不会空手而归。

**6. 20MB 的体积，来自「删」**

v1.4.0 移除 Chaquopy（Python 运行时），全部改原生接口调用，省下 10MB+；
零 `.so`，纯 Kotlin 实现签名、AES 解密与图片解扰。

---

## 功能

| 模块 | 能力 |
|---|---|
| 首页搜索 | 关键词 / 作者 / 标签 / JM 号；分类 chips；排序（最新 / 最多喜欢 / 总排名 / 月榜 / 周榜）；历史回填；分页；一键回顶 |
| 分类浏览 | 7 个分类（同人 / 单行本 / 短篇 / 韩漫 / 美漫 / 其他 / 3D）+ 分页加载 |
| 详情 | 竖版封面、JM 号一键复制、标签、简介展开、章节列表、开始 / 继续阅读 |
| 阅读器 | 左右翻页 / 竖向滚动、双击缩放、进度记忆、预取下一页 |
| 书架 | 已下载管理、阅读进度、收藏、列数（自适应 / 2 / 3 / 4）、筛选 |
| 下载 | 整本下载、智能并发、任务队列 / 重试 / 清理、实时速度与 ETA |
| 外观 | 5 套色板、亮暗 / 跟随系统、定时夜间、悬浮玻璃底栏、自定义图标 |

---

## 技术栈

| 项 | 值 |
|---|---|
| 语言 / UI | Kotlin · Jetpack Compose（Material 3） |
| 架构 | MVVM（ViewModel + StateFlow）+ Repository |
| 存储 | Room（KSP） |
| 网络 | OkHttp 4.12 + 自建 `JmApiClient`（签名、AES 响应解密、线路体检） |
| 图片 | Coil 2.6 + 自绘解扰解码 |
| 构建 | AGP 9.x · Gradle 9.7 · JDK 17 |
| SDK | minSdk 24 / targetSdk 34 |

---

## 构建

~~~bash
set JAVA_HOME=<你的 JDK 17>
gradlew.bat :app:assembleDebug
~~~

产物：`app/build/outputs/apk/debug/app-debug.apk`。

- 工程位于中文路径时需 `gradle.properties` 里的 `android.overridePathCheck=true`（已加）
- **不要加 `--offline`**：当前 AGP/Gradle 组合下离线模式会卡在 foojay 插件解析
- release 复用 debug 签名，仅便于本地装机；正式发布请换自己的 keystore

---

## 目录

~~~
app/src/main/java/com/example/jmcomicreader/   ← 物理目录沿用旧名，包名 com.example.jmreader
├─ data/api/         接口、签名解密、线路体检
├─ data/image/       图片解扰、整本下载器
├─ data/repository/  下载管理、调速器、SpeedMeter、配置
├─ ui/search/        首页（搜索 / 分类 chips / 结果网格）
├─ ui/detail/ library/ downloads/ reader/ settings/
└─ docs/             ARCHITECTURE / TASKS / CHANGELOG / lessons / screenshots
~~~

> 物理目录 `com/example/jmcomicreader/` 与包名 `com.example.jmreader` 不一致，是历史遗留，跨项目搬代码时注意。

---

## 更新日志

见 [docs/CHANGELOG.md](docs/CHANGELOG.md)。踩过的坑单独记在 [docs/lessons/](docs/lessons/)。

---

## 声明

本项目仅用于**个人本地阅读与管理**，不存储、不分发任何漫画内容，与内容提供方无关联。
请遵守所在地区法律法规及目标站点条款。
