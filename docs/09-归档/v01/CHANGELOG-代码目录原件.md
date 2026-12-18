# CHANGELOG.md 版本变更日志

> **倒序**（新在上）。一条 = 「日期 + 完整三段版本号」，其下逐条列改动。
> **详细版**（含原因与真机验证项）在 [`升级日志/`](升级日志/) 下同名文件，本文件是索引式汇总。
> ⚠️ `v1.2.x`~`v1.7.x` 中间缺号：早期版本未逐版留档。

---

2026-11-29 v2.5.7（设置页底栏「拉不回来」修复）
- **设置页不再参与底栏收放**（`MainScaffold.barCollapsible` 去掉 `Routes.SETTINGS`）。用户实测：设置页稍微下滑底栏就滑出屏幕，之后怎么拉都不回来。
- 根因是**自锁**：底栏收起时 `LocalBottomBarInset` 从 56dp 掉到 0，把页面唯一可滚动的余量一起收掉 → 内容刚好铺满时再也滚不动 → 下拉不产生 `consumed` → `acc` 永远到不了 +20px 阈值。现在留白恒定（删 `navFullyHidden`），并让 overscroll 的 `available.y > 0` 也算「拉出」，首页/书架同样受益。
- 真机验证项：设置页任意滑动底栏不动；首页/书架下滑收起后上滑能拉回；书架内容很少时底栏也不消失。
- **2026-12-07 复核**：clean 重建产物与服务器已发 `jmlite-2.5.7.apk` 逐条目（`classes*.dex` / `AndroidManifest.xml` / `resources.arsc`）SHA-256 全部一致 → 工作区代码 = 已发 2.5.7，无未发版补丁。本版还含：下载限流冷却跨轮累积修复（`AdaptiveDownloadTuner`，原 hold 恒顶 120s）· 设置页「屏蔽已拉黑 / 看完自动删除 / 网格默认(3列) / 夜间时段 HH:mm 校验」· 云同步入口 `runCatching`。详见 `升级日志/v2.5.7.md`。
2026-11-29 v2.5.6（触底自动加载 + 看完自动删除重实现 + 设置回显修复）〔2026-12-07 补记〕
- 搜索列表**触底自动加载更多**，保留 footer 手动按钮兜底（`SearchScreen.kt:180`）；屏蔽后的灰显 / 隐藏与历史「已隐藏」还原区在列表层落地。
- **整本看完自动删除**独立重实现（`reader_auto_delete_finished`）：停下载 → 删内容目录 → 级联清 DB，静默不退页（`ReaderViewModel.kt:109/148`）；与 v1.17.0 下线的旧机制不是同一套。
- **设置页回显修复**：配置键白名单漏列 8 个 → 已存值永远读不回，回显恒落在 fallback；补全后回显与功能一致（`SettingsViewModel.kt:62-70`）。
- 发版踩坑：`/api/apk/upload` 传 19 MB 包稳定 500 → 改走 `发布APK.ps1`（scp）；PS 5.1 下 `gradlew.bat 2>&1 | Select-String` 会把 WARNING 当错误中断。
  （详细：[升级日志/v2.5.6.md](../docs-android-lite/升级日志/v2.5.6.md)）
2026-11-29 v2.5.5（恢复屏蔽 + 搜索历史软删除 + 看完判定修复）〔日期未留档，2026-12-07 补记〕
- **恢复「屏蔽」**（DB v15→v16）：`comics.blocked` 列 + `BookDao.observeBlockedIds/setBlocked`（只切标记不删账本行）；搜索长按封面屏蔽；设置 `hide_blocked_in_search` 三档 off/hide/gray，默认 hide。
- **搜索历史软删除**：`search_history.hidden` 列 + `hide/restore/observeHiddenAggregated/purgeHidden/clearAll`；历史 chip 长按软删，「已隐藏 N 条」可还原。
- **看完判定修复**：末页有的判「已看完」、有的判「没看完且不能继续翻」（`ReaderViewModel.kt:142`）。
  （详细：[升级日志/v2.5.5.md](../docs-android-lite/升级日志/v2.5.5.md)）
2026-10-23 v2.2.4（变阻器切页延迟）
- **修「滑动变阻器后页面慢半拍才切换」**。`CompactTabBar.onDragEnd` 里 `go()` 排在 `knob.animateTo(...)` **之后**，而 `animateTo` 是 suspend —— 弹簧（stiffness 460 / damping 0.70）收敛要 0.5~1s，导航被压在动画后面。现在改为**松手先 `go()` 切页，吸附动画只做视觉收尾**。
- 根因是「把导航串在动画的协程里」。用户松手那一刻意图已经确定，动画是装饰、不是前置条件。
- 真机验证（logcat `NavSpeed` 标签）：`21:11:25.575 dragEnd → go(settings)` / `21:11:25.575 navigate → settings` —— **同一毫秒**，设置页立刻出现；修复前同一动作要等弹簧收敛。
- 顺带加了 `NavSpeed` 调试日志（`dragEnd` / `navigate` 两条），以后再出现「切页慢」可以直接看两个时间戳的差值，不用靠体感。
2026-10-23 v2.2.3（拆巨石）
- **`SearchScreen.kt` 921 行 → 543 行**，按职责拆出两个文件：`ui/search/SearchHeaderParts.kt`（342 行：`IosSearchField` 搜索框 + `CategoryFilterRow` 分类行 + `SortButton` / `SortPanel` / `SortOpt`）与 `ui/search/SearchPanels.kt`（约 200 行：`SearchSkeleton` 骨架屏 + `SearchHistoryPanel` 历史面板）。纯搬移，参数与调用点未改。
- 拆的理由不是「行数好看」，而是**每次改头部高度 / 收起动画 / 网格留白都要在 921 行里翻**，这两天踩的「封面被头部拖着走」「留白联动 collapse」都出在这一段。
- **`SearchHistoryPanel` 的毛玻璃必须自己画**：把外层内容层的已模糊图形层按面板位置平移后 `drawLayer` 进来（`blurSource` + `topOffset`），丢了这两个参数面板就退化成普通白卡片。真机截图确认：面板下方封面呈模糊透视，与原设计一致。
- 真机验证：搜索（悬疑）网格/封面/下载角标正常；点搜索框弹出历史面板，历史 chip 与毛玻璃均正常。
2026-10-23 v2.1.10 / v2.2.0 / v2.2.1（线路体检一轮）
- **静态兜底池**（`JmApiHost.FALLBACK_HOSTS`，6 条合并去重：cdnutc.me / cdngwc.club / cdngwc.cc / cdnutc.cc / cdnhjk.net / cdngwc.net）。此前 `refresh()` 失败只「沿用旧值」，冷启动旧值为空 → 一条线路都没有、首次搜索直接失败。
- **冷启动体检**（`warmUp()`）：并发探测「动态配置 ∪ 静态兜底」，按可用性 + 耗时排序，30 分钟内复用；Application 启动时预热由 `current()` 改为 `warmUp()`。
- **线路冷却**：探测超时的线路进 10 分钟冷却（`cooldownUntil`），`pickUsable()` 优先跳过；若全在冷却里仍会兜底返回一条，不至于直接失败。
- **配置落盘缓存**（6h TTL，SharedPreferences）：冷启动不再依赖 TOS 配置源可达性。
- 真机验证（20:48）：`体检完成（6/6 可用）→ cdngwc.net=2304ms, cdngwc.club=2568ms, cdngwc.cc=2573ms, cdnutc.me=2602ms, cdnhjk.net=4237ms, cdnutc.cc=5275ms`，搜索/封面正常。
- **两处实测教训**：① 探针超时 2.5s 太短 —— 5G 下 Cloudflare TLS 握手实测 0.7~4.3s，首版把 6 条全判超时（而搜索其实是通的），已放宽到 6s；② 一条都探不通时**不冷却任何线路**（多半是网络/探针问题，不是 6 条同时坏），保留原顺序照常请求。
- 顺带记录节点对比结论：官方硬编码 4 条（cdngwc.net/.cc/.club + cdnutc.me），我们动态配置 4 条（cdnhjk.net/cdnutc.cc/cdngwc.net/cdngwc.club），重合 2 条；详见 `docs-android-lite/_archive/2026-11-22归档/线路与CDN-最佳方案.md`（2026-11-22 归档；含 CDN 建连实测：jmapiproxy2.cc 659ms 明显快于 jmapiproxy1.cc 1301ms，但代码仍把后者排第一，待 P1 处理）。
2026-10-23 v2.1.9
- **调速器补上「工作量感知」**：漫画体量差得远（单章几十页 vs 几十章上千页），原来调速只看速率与在飞数，对体量一无所知。现在下载器拿到章节清单后回报 `onBookPlan(albumId, 总张数)`、每张完成回报 `onBookProgress`、结束时 `onBookFinished`，调速器据此算全局余量：
  - **小体量直接起跑**：单本且剩余 ≤ 220 张时，跳过压测/爬坡，并发直接设成「剩余张数」（夹在 8..上限），日志「小体量（剩 N 张）：跳过压测，图片并发直接设为 X」。理由：爬坡 + 压测的固定成本 12s，比这类书本身还长；
  - **余量不足以摊薄成本就不升**：`remaining > curImages * 3` 才允许加性增，避免「升上去就下完了」；
  - 余量信息同时让多本场景的判断更准：几本小书叠加也会被算进总余量，不会因为「单本快下完」就误判尾段。
- 真机顺带观察到：同一网络下同一本书 `30 → 1.55MB/s`、`60 → 1.14MB/s`，与前一天「60 明显更快」相反 —— **并发最优值随书、随时段波动**，这正是保留「每次下载开头实测 + AIMD 跟踪」的理由，不要写死某个值。
- 小体量分支尚未真机复现（自动化的搜索结果碰巧都是几百张的大书），逻辑路径待一本 ≤220 张的书验证。
- **智能调速补上「多本并行」这条腿**。v2.1.7 之前调速器虽然算了「同时下载本数」，但决策链里只有一种反应：名额没打满 → 降图片并发。用户一次下 3 本时，这个分支等于持续自我阉割（每本各开几十条连接本来就需要更多名额）。现在：
  - 名额空闲且**还有书排队** → 优先 `同时下载本数 +1`（多本并行通常比单本堆连接更容易吃满带宽），不再降图片并发；
  - 排队 ≥2 本时，本数**每窗口就能 +1**（原来要连续 2 个窗口），且仅在名额没打满时才加，避免超订；
  - 同一窗口最多加一次本数（`booksRaised` 去重，防止两条分支各加一遍）。
- **批量下载时跳过并发压测**：一次排队 ≥2 本时，直接按设置上限起跑、同时开 2 本，交给 AIMD 微调。原因：全局名额被多本共享，「单本三档压测」的「在飞数」被书数限制，测出来必然失真，还要白等 12 秒不让排队书开工。日志会打印「批量下载（排队 N 本）：跳过并发压测，直接并发 X 起跑」。
- 本轮真机只验证到「单本压测路径」（`30 → 0.12`、`60 → 1.80`，100 档因书下完未打满被判定作废）；**多本路径未经真机观测** —— 自动化脚本每次只能成功排进 1 本，需手动一次下 2~3 本看上述日志确认。
2026-10-23 v2.1.7
- **下载速度统计重构：全项目唯一口径 `SpeedMeter`**。此前同一时刻有 4 套算法能给出 4 个不同数字：下载器 1s 采样（只算峰值）、`DownloadsViewModel` 用两次轮询字节差估、`DetailViewModel` 再写一遍、`AdaptiveDownloadTuner` 又按 2s 窗口自己算。现在统一为 `data/repository/SpeedMeter.kt`：`addBytes()` 进、`currentBps()/smoothedBps()/averageBps()/peakBps()` 出，内部是「时间戳+累计字节」环形样本（16×250ms 覆盖 3s），**按真实经过时间算**，与轮询节奏无关；`DownloadSpeed` 同时维护全局与每本书两个计量器。
- **两个 ViewModel 的差值估算全部删掉**：`DetailViewModel` / `DownloadsViewModel` 现在直接 `DownloadSpeed.forBook(id).currentBps()`，不再依赖「两次轮询间隔」——轮询抖动、后台被节流都不再让数字乱跳或归零。真机验证：详情页浮层稳定显示 `图片 125/825 · 6.0 MB/s`。
- **压测改用新口径并加两道闸**：`AdaptiveDownloadTuner` 不再自己数字节，`mbps` 取自 `DownloadSpeed.currentMbps()`；压测窗口用「档位起始的累计字节差 ÷ 真实经过时间」，并新增「在飞 < 档位 80% 即判本档作废」。真机实测生效：`30 → 2.20MB/s`、`60 → 5.07MB/s`、`100 未打满（在飞 17）本档作废`，结论自动落到 60（此前同场景会虚报一个假峰值）。
- 完成摘要的峰值速度改由 `SpeedMeter.peakBps()` 提供，删除下载器里那条只为算峰值的 1s 采样数学（保留 1s 心跳让窗口滚动）。
2026-10-23 v2.0.9
- **分类浏览页接上 UI**（此前 `categoriesFilter()` 早就实现、却一直没有调用点）：新增 `ui/category/CategoryScreen.kt` + `Routes.CATEGORY`，入口在搜索页分类行最左侧的「分类」chip；7 个分类 chip（`doujin/single/short/hanman/meiman/another/3D`）+ 3 列网格 + 加载更多，接口失败如实提示而不是空列表。
- **线路配置源改为并行拉取**：`JmApiHost.refresh()` 原来串行试两个源，第一个源挂掉要等满 `readTimeout(12s)` 才轮到第二个；改为 `async/awaitAll`，最坏只花一个超时，仍按原顺序取首个成功解密的源。
- **去掉 `abiFilters`**：项目零 `.so`（Chaquopy 已移除），限制 `arm64-v8a` 不再减包，只会把 32 位机 / x86 模拟器挡在安装外。
- **清理 Python 残留**：删除 `useNativeDownloader` 与「失败回退 Python」的过期说明（v1.4.0 起原生下载器是唯一路径）。
- **全站内容区向两侧扩宽**：新增令牌 `pageEdge(8dp)`，搜索页 / 书架 / 设置 / 详情 / 分类页的横向页边距全部从 20dp 收到 8dp（正文纵向间距与详情页纵向 20dp 不变）；右端「最新 ∨」贴边。**底部导航胶囊保持原样**（自有 12dp 浮动边距，未参与）。
- 本轮**未真机验证**：分类页接口/布局、并行拉取的效果都要装机看。
2026-10-23 v2.0.8
- 动画流畅度：`MainActivity` 启动时请求**同分辨率最高刷新率**（`preferredDisplayModeId` + `preferredRefreshRate`），对齐知识库的 `setHighestRefreshRate()`。
- 照知识库新增 `PreloadCovers`：按滚动速度提前预取 4/8/12/16 张封面，卡片与预加载共用显式 `coverSize`，保证 Coil 缓存命中。
- `ComicCard` 去掉无条件的 `.alpha(1f)` 图层；`jmEnter` 增加滚动判断，开始滚动后新进入视口的封面不再淡入。
- **修掉收起时的「小冲刺」**：原来导航进度到 99.5% 时底部 padding 从 `tabBarTotal` 瞬间归零；改为测量阶段按 collapse 连续收缩，缓动从 EaseDecel 换标准缓动。
- **头部改为悬浮玻璃层**：搜索/分类叠在网格上方，按底栏 collapse 滑出屏幕顶部（越过状态栏）；网格本身不做任何布局位移、也不留顶部 padding，封面不再被头部带走。头部半透明，收起后直接露出下面的漫画，顶部/底部都不留空白。
- 导航栏改为**悬浮椭圆胶囊 48dp**：左右 12dp 浮动、底部安全距；选中项背后是随 Tab 滑动的半透明药丸（滑动变阻器式滑块），图标 22dp / 文字 12sp 不变。
- **变阻器导航键**：滑块 1:1 跟手（拖动时不跑动画）、每跨一档轻微震动、松手 spring 吸附到最近 Tab 并切页；点击 Tab 时滑块平滑滑过去。
- **彩色玻璃导航美术**：胶囊 = 玻璃底色 + 左紫/中青/右橙浸染 + 斜向高光 + 顶部镜面线 + 1dp 描边；滑块 = 同色玻璃渐变 + 内反光 + 同色投影，拖动时轻微放大。
- **四套导航风格**（`NavStyleState`）：极光彩玻 / 冷白玻璃 / 霓虹玻璃 / 极简玻璃；设置 → 外观可切换，**长按导航任意 Tab 循环切换**并 Toast 提示，选择持久化。
- 搜索框 56 → **48dp**（与下载按钮同高），标题行 64 → 56dp。
- 分类行 40 → **32dp**，内容区顶部留白 12 → **4dp**。
- 去掉底部导航的 8dp 阴影，以及搜索页底部重复的 12dp 留白 —— 修掉导航上方那条与封面占位同色的灰带。
- 删除未搜索时的引导空态（大搜索图标 +「输入关键词开始搜索」+「支持关键词 / 作者 / 标签 / JM 号」）。
- 搜索加载改为**封面骨架屏**（两列三行、呼吸透明度），放在展开头部下方；不再用转圈。
- 搜索框 48 → **44 → 40dp**、标题行 56 → **48dp**，圆角 24 → 16dp（更扁的圆角矩形），并去掉页面顶部内边距，整体上移。
- 底栏改半透明玻璃白（`surface@86%` + 1dp 细边线），分类 chip 未选中改半透明白底。
- 书架多选工具栏删除「未读」「已读」，只保留全选 / 退出；删除所选按钮保留。
- **真透明玻璃**：内容不再被容器裁掉，铺满整屏并从底栏背后滚过（页面用 `contentPadding.bottom` 留栏高）；底栏改上浓下透渐变 + 顶部高光 + 1dp 描边。
- 导航图标彩色化：首页紫 / 书架青 / 设置橙，选中态带同色径向光晕；搜索框与分类 chip 改上亮下透玻璃渐变。
- 开屏动画支持**点一下直接跳过**；低占用实时渲染开屏记入 `TASKS.md` 待做。
  （详细：[升级日志/v2.0.8.md](../docs-android-lite/_archive/升级日志-原文件/v2.0.8.md) ・ [v2.0.8 Release](https://github.com/chenxi101w/JM-Lite-Android/releases/tag/v2.0.8)）

2026-10-23 v2.0.7
- 首页头部按知识库里的首页布局记录重做：**删掉「首页」文字**，搜索框直接占标题位，右缘抵到下载按钮。
- 搜索栏外观按知识库里的搜索栏记录：56dp 高、24dp 圆角、1dp 描边（聚焦变 primary）、右侧 primary 搜索图标。
- 分类 chip 按知识库里的分类 chip 记录：20dp 圆角，选中 = primary 底 + onPrimary 字；未选中 = 透明底 + 1dp 描边。
- 底部导航按知识库里的底栏记录**简化**：通栏 surface + 8dp 阴影（去掉玻璃胶囊 / 上缘高光 / 描边阶梯），52dp 高、22dp 图标 + 12sp 文字，选中 primary 加粗。
  （详细：[升级日志/v2.0.7.md](../docs-android-lite/_archive/升级日志-原文件/v2.0.7.md)）

2026-10-22 v2.0.6
- 接口语言 `lang=TW` → **`lang=CN`**（两处：主请求 / `chapter_view_template`），标签、标题等接口文本改回简体中文。
  （详细：[升级日志/v2.0.6.md](../docs-android-lite/_archive/升级日志-原文件/v2.0.6.md)）

2026-10-22 v2.0.5
- **反转收放方向**（真机反馈）：下拉（`consumed.y > 0`）→ 拉出导航/搜索；上推（`consumed.y < 0`）→ 收起。阈值 20px / 8px。
- **收起后漫画区铺满整屏**：导航完全收起时释放底部留白（`derivedStateOf` 只在跨过 99.5% 时翻转，不逐帧重组）。
  （详细：[升级日志/v2.0.5.md](../docs-android-lite/_archive/升级日志-原文件/v2.0.5.md)）

2026-10-22 v2.0.4
- 顶部头部与底部导航改为**共用一份收放进度**：同一方向、同一阈值、同一段动画。原先搜索页 6px / 底栏 48px 两套判定，手指一动顶部收了底栏不动。
- 收放方向明确：手指从下往上滑（列表向下滚）→ 收起；从上往下滑 → 拉出；收起阈值 20px、拉出 8px。
- 设置页也支持底部导航收放（原只有首页/书架）。
- 转场动画优化：详情页改「位移 + 淡入」共享轴（300/260ms），阅读器淡入 + 0.97→1 轻缩放。
- 搜索框占位文案改为「搜索漫画、作者或 JM 号」。
  （详细：[升级日志/v2.0.4.md](../docs-android-lite/_archive/升级日志-原文件/v2.0.4.md)）

2026-10-22 v2.0.3
- 首页布局重做（用户反馈「搜索和分类布局反人类」）：搜索栏改为**常驻**（标题行下方），不再需要点右上角放大镜切换整行；标题行只保留「首页 + 下载」。
- 分类行保留一行 chip；排序按钮去掉胶囊底色，改成「最新 ∨」文字按钮，避免和分类 chip 混淆。
- 修复 2.0.2 遗留的裁切：移除 `bleedHorizontal`，标题 / 分类 / 图标 / 排序统一对齐 20dp。
- 头部高度：标题 64 + 搜索 64 + 分类 40（+ 排序面板 40），滚动时整块收放。
  （详细：[升级日志/v2.0.3.md](../docs-android-lite/_archive/升级日志-原文件/v2.0.3.md)）

2026-10-22 v2.0.2
- 修下载状态错乱：v2.0 队列化后 `downloadAlbum()` 入队即返回，详情页/阅读器/搜索卡片仍按「返回=完成」处理 → 进度浮层瞬消、阅读器误弹「下载完成」、搜索转圈瞬复位。新增 `awaitCompletion()` 等终态。
- 修作者/标签搜索：`BookLibrary.search()` 曾对 `mode != keyword` 直接返回空 → 详情页点作者/标签搜不出东西；现统一按关键词发送。
- 修搜索重复请求：零结果时最多发 3 次同样的接口请求 → 收敛为 1 次。
- 修搜索竞态：取消异常被当成失败覆盖新搜索的 Loading（已 rethrow）；加载更多失败回退页码。
- 下载管理空队列不再每秒查库，改为挂起等 Room Flow 推送。
- 内存：详情缓存改 LRU(12)，删除零调用的封面 `loadImage()`/每次新建 OkHttpClient 死代码。
- 启动：默认配置 30 次查询 → 1 次；设置页占用统计排除缓存与漫画目录，避免重复统计与全量遍历。
- 阅读器：每页 `ImageRequest` 复用；取消异常不再写 Error。
- 修首页布局裁切（真机实测）：「首页」标题与第一个分类 chip「全部」都被裁掉左半边；原因是 20261019 的「出血到屏幕边」方案（`bleedHorizontal`）与页面 20dp 页边距叠加。已移除出血，标题/图标/分类/排序统一对齐 20dp 页边距。
  （详细：[升级日志/v2.0.2.md](../docs-android-lite/_archive/升级日志-原文件/v2.0.2.md)）

2026-10-22 v2.0.0
- 版本号 `v1.31.0(100)` → **`v2.0.0(200)`**：作为 v1.29~v1.31 三轮视觉/布局重构后的对外大版本。
- **Tab 回退修复**（工作区改动，代码注释标 v2.0.1，暂未单独升 versionCode）：从下载/详情等叠加页点「首页」会"点了没反应/叠页" → 改为 `popBackStack` 到起始目的地；VM 已提升到 NavHost 作用域，页面记忆不丢。
- 修构建阻断：AGP 9.x 对**中文路径**硬校验 → `gradle.properties` 增加 `android.overridePathCheck=true`（此前 CLI `assembleDebug` 直接 BUILD FAILED）；`assembleDebug` 实测通过，APK 19.7MB。
- 构建配置更正：JDK 用 `D:\App\Code\Android\jbr`；**不再使用 `--offline`**（当前 Gradle 9.7.1 / AGP 9.3.0 组合下离线会卡在 foojay 插件解析）。
- 文档对齐：`README.md` 重写为轻量版实际形态——删除完整版 v6.0.6 的推荐流 / 订阅 / 标签库 / 同义词 / Chaquopy / AGP 8.7 等过期描述。
- 清理：删除 `Navigation.kt` / `MainScaffold.kt` 中临时 `NavDiag` 日志；修复 `gradle.properties` 多条注释行丢失 `#` 的畸形写法。
  （详细：[升级日志/v2.0.0.md](../docs-android-lite/_archive/升级日志-原文件/v2.0.0.md)）

2026-10-19 v1.31.0
- 布局骨架级重构（规范在 `docs-android-lite/_archive/2026-11-22归档/方案/20261019_布局重构规范.md`，2026-11-22 归档）：10 处文件变更，对齐知识库。
- 新增 `BackToTopButton`（40dp 圆形，fade+slide 220/160ms），已挂搜索/书架/详情/下载四页。
- 详情页重构：120×160 竖版封面、JmIdChip（复制+Toast）、简介 4 行收起+展开、「开始阅读·第N话」48dp 主按钮、章节行 Card→Surface(8dp)。
- 搜索页新增历史区块（既有 recentSearches Room 流纯 UI 消费）；书架标题头改网格首项随内容滚走；下载卡 Card→Surface(12dp)；设置页 AppHeader 改头行式（左对齐+版本号）。
- 底栏玻璃降级阶梯：API 33+ / 31–32 / <31 三档（tint/描边/高光按 API 递减）；Tab 文字 labelMedium(12sp)。
- 令牌扩展：JmSpace.pageLg=20dp；JmShape 增 thumb=8dp / categoryCard=14dp / chip20=20dp。
- 跳过项备案：底栏真实 blur（内容层避让栏后无内容，前置=内容延伸到栏下）、搜索历史清除按钮（需新增 DAO 方法）、下载卡小封面（Download 实体无 coverUrl）。
  （详细：[升级日志/v1.31.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.31.0.md)）

2026-10-18 v1.30.0
- 冷白视觉规范 58 条 + 动效规范 9 点全量落地（两份规范在 `docs/方案/20261018_*`）。
- 设置页去六色：彩色 tint 全清、渐变底→白底 + 1dp 描边、圆角 20→16（冷白语言最大残留清零）。
- 新增公共组件：`JmChip`（迁出 SearchScreen 私有 chip，3 处重复收敛为 1）、`StateViews`（统一空/错误态，250ms 减速进场）。
- 修搜索无结果 = 纯白屏的真 bug：新增空结果态。
- 新增动效令牌 `JmMotion`：5 档时长 + 3 缓动；系统关动画时全部瞬时完成；列表进场首屏 8 项 30ms 错峰、翻页不重播。
- 底栏 Tab 按下态：8% 灰背景 + 内容变淡，无涟漪（收放逻辑未动）。
- 搜索页行高全归网格、SortButton 去 ripple 换缩放 + 箭头旋转、排序面板 220/160ms 展开/收起、错误态加重试。
- 设置两页 9 处 Card 白底 + 描边、间距归 16/12；书架/下载/详情/发现空态统一、详情错误加重试、骨架 Crossfade 250ms。
- 三处有据偏离备案：章节间距改行顶 8dp、下载空态按钮降级 Text、颜色动画改 `tween<Color>`（jmTween 类型不匹配）。
  （详细：[升级日志/v1.30.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.30.0.md)）

2026-10-18 v1.29.0
- 新增「冷白极简」主题（clean）并设为默认：surface 体系去粉调、改中性冷灰（修 UI 审查报告第 1 条最致命项）。
- 形状收敛：`JmShape`/`JmShapes` 从 9 档圆角收到 4 档（8/12/16/50%，弹层 28）。
- 间距归 4pt 网格：搜索栏 46→48、分类行 42→40、排序面板 44→40、chip 30→32；新增 `JmSpace` 令牌。
- 补按下态：分类 chip 缩放 0.96 + 底色加深；排序按钮加涟漪。
- 底栏去投影改 1dp 描边，边距 13/15→12/16，圆角 15→16。
- 新增开屏动画 `JmSplash`（Compose 实写）：图标卡片 360° 旋转 + 厚度 + 高光，2.4s 淡出。
- 修三处默认主题不一致（MainActivity=violet / SettingsViewModel=ink / ThemeState=violet）→ 统一 clean。
  （详细：[升级日志/v1.29.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.29.0.md)）

2026-10-16 v1.28.1
- v1.28.0 我按推测写了 md(总排名) / mv_m(月排名) / mv_w(周排名) —— 全是无效值。
- 【构建脚本】移除「编译后自动拷贝到共享 `apk/` 目录」的任务与 `finalizedBy` 挂钩（该目录已废弃删除，拷贝会在每次构建时把它重新创建出来）。APK 现在只留在标准位置 `app/build/outputs/apk/debug/`。**已真跑 `assembleDebug` 验证：BUILD SUCCESSFUL、退出码 0、`apk/` 未被重新创建。**
  （详细：[升级日志/v1.28.1.md](../docs-android-lite/_archive/升级日志-原文件/v1.28.1.md)）

2026-10-16 v1.28.0
- 原实现用 M3 的 OutlinedTextField —— 它获得焦点时会画一圈主题色描边，
  （详细：[升级日志/v1.28.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.28.0.md)）

2026-10-16 v1.27.3
- 设置页顶部那个图标（SettingsScreen.AppHeader）原来是：
  （详细：[升级日志/v1.27.3.md](../docs-android-lite/_archive/升级日志-原文件/v1.27.3.md)）

2026-10-16 v1.27.2
- 用户说知识库的底栏「会随滑动收起/出现」，我两次用「源码里没有」当证据否定它：
  （详细：[升级日志/v1.27.2.md](../docs-android-lite/_archive/升级日志-原文件/v1.27.2.md)）

2026-10-16 v1.27.1
- v1.27.0 里底栏收放是这么做的：
  （详细：[升级日志/v1.27.1.md](../docs-android-lite/_archive/升级日志-原文件/v1.27.1.md)）

2026-10-16 v1.27.0
- 用户反馈（原文）：
  （详细：[升级日志/v1.27.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.27.0.md)）

2026-10-15 v1.26.0
- 版本号：versionName 1.26.0 / versionCode 91
  （详细：[升级日志/v1.26.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.26.0.md)）

2026-10-15 v1.25.0
- 版本号：versionName 1.25.0 / versionCode 90
  （详细：[升级日志/v1.25.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.25.0.md)）

2026-10-16 v1.24.0
- 版本号：versionName 1.24.0 / versionCode 89
  （详细：[升级日志/v1.24.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.24.0.md)）

2026-10-15 v1.23.0
- 版本号：versionName 1.23.0 / versionCode 88
  （详细：[升级日志/v1.23.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.23.0.md)）

2026-10-15 v1.22.1
- 版本号：versionName 1.22.1 / versionCode 87
  （详细：[升级日志/v1.22.1.md](../docs-android-lite/_archive/升级日志-原文件/v1.22.1.md)）

2026-10-15 v1.22.0
- 版本号：versionName 1.22.0 / versionCode 86
  （详细：[升级日志/v1.22.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.22.0.md)）

2026-10-15 v1.21.0
- 版本号：versionName 1.21.0 / versionCode 85
  （详细：[升级日志/v1.21.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.21.0.md)）

2026-10-15 v1.20.0
- 版本号：versionName 1.20.0 / versionCode 84
  （详细：[升级日志/v1.20.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.20.0.md)）

2026-10-15 v1.19.2
- 版本号：versionName 1.19.2 / versionCode 83
  （详细：[升级日志/v1.19.2.md](../docs-android-lite/_archive/升级日志-原文件/v1.19.2.md)）

2026-10-15 v1.19.1
- 版本号：versionName 1.19.1 / versionCode 82
  （详细：[升级日志/v1.19.1.md](../docs-android-lite/_archive/升级日志-原文件/v1.19.1.md)）

2026-10-15 v1.19.0
- 版本号：versionName 1.19.0 / versionCode 81
  （详细：[升级日志/v1.19.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.19.0.md)）

2026-10-15 v1.18.0
- 版本号：versionName 1.18.0 / versionCode 80
  （详细：[升级日志/v1.18.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.18.0.md)）

2026-10-15 v1.17.0
- 版本号：versionName 1.17.0 / versionCode 79
  （详细：[升级日志/v1.17.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.17.0.md)）

2026-10-15 v1.16.1
- 版本号：versionName 1.16.1 / versionCode 78
  （详细：[升级日志/v1.16.1.md](../docs-android-lite/_archive/升级日志-原文件/v1.16.1.md)）

2026-10-14 v1.16.0
- 知识库的主题代码只有 3 个文件、全部黑白灰——它的"好看"不在颜色而在分层克制：
  （详细：[升级日志/v1.16.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.16.0.md)）

2026-10-14 v1.15.0
- - 书架删除（单本/批量）：从「彻底删除不可恢复」→「删本地内容并进回收站，可在回收站恢复或彻底删除」；
  （详细：[升级日志/v1.15.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.15.0.md)）

2026-10-14 v1.14.0
- 翻到第 N 页时，把 N+1 / N+2 页提前 enqueue 进 Coil 内存缓存（复用
  （详细：[升级日志/v1.14.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.14.0.md)）

2026-10-14 v1.13.0
- - 每本独立进度通知：第 X 张图 / 共 N 张的进度条，实时刷新（1s 轮询进度文件，与下载管理页同一真源）。
  （详细：[升级日志/v1.13.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.13.0.md)）

2026-10-08 v1.12.0
- books + comic_status + read_progress 三表合一为 comics 单表——一行 = 一本「看过的」漫画，
  （详细：[升级日志/v1.12.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.12.0.md)）

2026-10-08 v1.11.0
- - 长按卡片 → 进入多选模式（首本默认选中，卡片主色描边高亮）
  （详细：[升级日志/v1.11.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.11.0.md)）

2026-10-15 v1.10.0
- 设置 → 书架 → 云同步。开启后，把本地「看过的漫画」账本（comic_status 全集的 JM 号）与用户自己的阿里云 ECS 双向合并：
  （详细：[升级日志/v1.10.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.10.0.md)）

2026-10-08 v1.9.0
- 解扰要用的 num 由三个东西决定：(scramble_id, aid, 文件名stem)。
  （详细：[升级日志/v1.9.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.9.0.md)）

2026-10-06 v1.8.9
- 脚本 .workbuddy/tmp/bench_jm_dl2.py，30 张真实图（photoId=1477121），
  （详细：[升级日志/v1.8.9.md](../docs-android-lite/_archive/升级日志-原文件/v1.8.9.md)）

2026-10-06 v1.8.8
- v1.8.3 我为了解决「速度读数跳动」，把速度算法从
  （详细：[升级日志/v1.8.8.md](../docs-android-lite/_archive/升级日志-原文件/v1.8.8.md)）

2026-10-06 v1.8.7
- 用 pip install jmcomic 装回官方库（C:/Users/Administrator/.workbuddy/binaries/python/envs/default）实测：
  （详细：[升级日志/v1.8.7.md](../docs-android-lite/_archive/升级日志-原文件/v1.8.7.md)）

2026-10-06 v1.8.6
  （详细：[升级日志/v1.8.6.md](../docs-android-lite/_archive/升级日志-原文件/v1.8.6.md)）

2026-10-06 v1.8.5
- v1.8.4 我把「性能调优」和「逻辑修正」混在一版里一起发了。
  （详细：[升级日志/v1.8.5.md](../docs-android-lite/_archive/升级日志-原文件/v1.8.5.md)）

2026-10-06 v1.8.4
- NativeAlbumDownloader.download() 里拉章节图片清单是一句串行 for：
  （详细：[升级日志/v1.8.4.md](../docs-android-lite/_archive/升级日志-原文件/v1.8.4.md)）

2026-10-06 v1.2.7
- 版本号：versionName 1.2.7 / versionCode 22
  （详细：[升级日志/v1.2.7.md](../docs-android-lite/_archive/升级日志-原文件/v1.2.7.md)）

2026-10-06 v1.2.6
- 版本号：versionName 1.2.6 / versionCode 21
  （详细：[升级日志/v1.2.6.md](../docs-android-lite/_archive/升级日志-原文件/v1.2.6.md)）

2026-10-02 v1.2.5
- 版本号：versionName 1.2.5 / versionCode 20
  （详细：[升级日志/v1.2.5.md](../docs-android-lite/_archive/升级日志-原文件/v1.2.5.md)）

2026-10-02 v1.2.4
- 版本号：versionName 1.2.4 / versionCode 19
  （详细：[升级日志/v1.2.4.md](../docs-android-lite/_archive/升级日志-原文件/v1.2.4.md)）

2026-10-01 v1.2.3
- 版本号：versionName 1.2.3 / versionCode 18
  （详细：[升级日志/v1.2.3.md](../docs-android-lite/_archive/升级日志-原文件/v1.2.3.md)）

2026-10-01 v1.2.2
- 版本号：versionName 1.2.2 / versionCode 17
  （详细：[升级日志/v1.2.2.md](../docs-android-lite/_archive/升级日志-原文件/v1.2.2.md)）

2026-10-01 v1.2.1
- 版本号：versionName 1.2.1 / versionCode 16
  （详细：[升级日志/v1.2.1.md](../docs-android-lite/_archive/升级日志-原文件/v1.2.1.md)）

2026-10-01 v1.2.0
- 版本号：versionName 1.2.0 / versionCode 15
  （详细：[升级日志/v1.2.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.2.0.md)）

2026-09-30 v1.1.9
- 版本号：versionName 1.1.9 / versionCode 14
  （详细：[升级日志/v1.1.9.md](../docs-android-lite/_archive/升级日志-原文件/v1.1.9.md)）

2026-09-30 v1.1.7
- 版本号：versionName 1.1.7 / versionCode 10
  （详细：[升级日志/v1.1.7.md](../docs-android-lite/_archive/升级日志-原文件/v1.1.7.md)）

2026-09-30 v1.1.5
- 版本号：versionName 1.1.5 / versionCode 8
  （详细：[升级日志/v1.1.5.md](../docs-android-lite/_archive/升级日志-原文件/v1.1.5.md)）

2026-09-29 v1.1.3
- 版本号：versionName 1.1.3 / versionCode 6
  （详细：[升级日志/v1.1.3.md](../docs-android-lite/_archive/升级日志-原文件/v1.1.3.md)）

2026-09-29 v1.1.1
- 版本号：versionName 1.1.1 / versionCode 4
  （详细：[升级日志/v1.1.1.md](../docs-android-lite/_archive/升级日志-原文件/v1.1.1.md)）

2026-09-29 v1.1.0
- 版本号：versionName 1.1.0 / versionCode 3
  （详细：[升级日志/v1.1.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.1.0.md)）

2026-09-29 v1.0.0
- 版本号：versionName 1.0.0 / versionCode 1
  （详细：[升级日志/v1.0.0.md](../docs-android-lite/_archive/升级日志-原文件/v1.0.0.md)）
