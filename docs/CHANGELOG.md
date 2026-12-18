# CHANGELOG.md 版本变更日志

> **本文件是本端版本日志的唯一真源**（准则 G-4.1 五件套之一）。倒序（新在上），一条 = 「日期 + 完整三段版本号」。
> **详版在哪**：v2.5.0 ~ v2.5.7 见文末 [附录](#附录--现行详版原文-v250--v257)；v2.0.8 及更早的单版原文在 `09-归档\v01\升级日志\`（61 篇）。
> **缺口**：`v1.2.x`~`v1.7.x` 早期未逐版留档；`v2.0.9`~`v2.4.9` 无详版，只有本索引行（原缺口说明一并归档）。
> ⚠️ 代码目录不再放 CHANGELOG（原 `android-lite\CHANGELOG.md` 已并入本文件，原件冻结在 `09-归档\v01\`）。

---

## 未发布（基于 v2.5.9 / 241）

- **下载页减法简化**：四格统计并入筛选 Tab；全部暂停/继续、清理完成、清空历史收进右上角菜单；任务卡去掉状态胶囊、顶部色条、标签与技术长信息，标题升至 18sp，主按钮统一为暂停/继续/重试/重新下载；失败原因移入 `⋯`，已完成且在本地的任务主操作改为「阅读」（进详情续读）。
- **书架右上新增下载入口**：位于「共 N 本」左侧，空书架与有书状态均可用。
- **设置顶部图标黑边修复**：去掉渐变容器与内层 padding，图标直接按 56dp 圆角裁切。
- **恢复原默认图标**：从远程历史 `8e7b6348`（v1.19.2）取回 3D 彩色书本，覆盖 5 个分辨率与设置页预览；原 JM 字母资源备份在 `E:\4-存档\_scratch\jm-icons\jm-letter-backup-20261213\`。
- 验证：`:app:assembleDebug` 成功；已安装到 iPA2375，设置图标、书架跳转下载页、桌面图标均真机确认；下载任务为空，任务卡与失败态尚未真机走查。

2026-12-12 v2.5.9（下载页 UI 布局全面优化）
- **顶部四格数据总览**（`DownloadsScreen.SummaryStatsRow` + `StatCell`）：新增 全部 / 下载中 / 已完成 / 失败 四格卡（图标 + 数字 + label，1dp outlineVariant 描边、无投影）。数字只在总览卡出现一次——四个筛选 chip 去掉角标数字，消除重复。
- **状态三通道**（`StatusBadge`）：由纯图标 badge 改为「颜色 + 图标 + 文字」胶囊（下载中 / 排队 / 已暂停 / 失败 / 已完成），下载中保留环形进度；胶囊用 surfaceContainerHigh + 1dp 描边，替代旧 28dp 纯图标。
- **正文可读性与触控**（G-1.7）：正文/元信息 labelSmall·bodySmall 统一提到 bodyMedium（14sp）；缩略图 52×70 → 64×86dp；主操作按钮 min 84×48dp（widthIn）。
- **卡片去投影**：下载卡 tonalElevation=1.dp 改为 1dp outlineVariant 描边（surface + 描边，遵循全项目去投影规范）。
- **进度过渡提速**：两处 animateFloatAsState tween 550ms → 180ms（summary-progress / download-progress）。
- **页面迭代位**：原型 / 探针 / 截图收进 `前端\页面迭代\下载页\2026-12-12-全面优化\`（见该夹 `说明.md`）。
2026-12-08 v2.5.8（下载调度下限 + 并发日志 + 夜间时段校验）
- **智能调速天花板下限不再被强抬到 8**（`AdaptiveDownloadTuner`）：新增 `MIN_CEILING_IMAGES = 1` 与 `floorFor(ceil) = minOf(FLOOR_IMAGES, ceil.coerceAtLeast(1))`，用户在设置里把并发设成 1 / 2 / 4 时按用户值压测。旧写法 `raw.coerceIn(FLOOR_IMAGES, ceil)` 在天花板 < 8 时会抛 `IllegalArgumentException`（`coerceIn(lo, hi)` 要求 `lo <= hi`）。
- **下载并发日志改打真实生效值**（`DownloadManager.refreshConcurrency()`）：智能调速开启时打 `AdaptiveDownloadTuner.currentBooks.coerceIn(1, SMART_MAX_BOOK_CONCURRENCY)`、关闭时打 `bookConcurrency`，并附 `[智能调速生效] / [智能调速已关闭]` 标记与 `inFlightImages`。旧日志只打用户设置值，与实际并发对不上。
- **设置页夜间时段补 `HH:mm` 校验**（`SettingsGroupScreen.NightTimeDialog`）：`normalize()` 做全角冒号转半角、去空格、`h 0..23` / `m 0..59` 判定，输出 `%02d:%02d`；非法输入红字提示且不落盘，起止时间相同也拦。此前非法输入会被 `MainActivity.parseHHMM` 静默 coerce 成 0:00 / 23:59。
- 构建验证：`./gradlew :app:assembleDebug` → `BUILD SUCCESSFUL in 26s`（40 tasks: 5 executed, 35 up-to-date）。残留警告仅 `Icons.Filled.MenuBook` deprecated（无害）。
2026-11-29 v2.5.7（设置页底栏「拉不回来」修复）
- **设置页不再参与底栏收放**（`MainScaffold.barCollapsible` 去掉 `Routes.SETTINGS`）。用户实测：设置页稍微下滑底栏就滑出屏幕，之后怎么拉都不回来。
- 根因是**自锁**：底栏收起时 `LocalBottomBarInset` 从 56dp 掉到 0，把页面唯一可滚动的余量一起收掉 → 内容刚好铺满时再也滚不动 → 下拉不产生 `consumed` → `acc` 永远到不了 +20px 阈值。现在留白恒定（删 `navFullyHidden`），并让 overscroll 的 `available.y > 0` 也算「拉出」，首页/书架同样受益。
- 真机验证项：设置页任意滑动底栏不动；首页/书架下滑收起后上滑能拉回；书架内容很少时底栏也不消失。
- **2026-12-07 复核**：clean 重建产物与服务器已发 `jmlite-2.5.7.apk` 逐条目（`classes*.dex` / `AndroidManifest.xml` / `resources.arsc`）SHA-256 全部一致 → 工作区代码 = 已发 2.5.7，无未发版补丁。本版还含：下载限流冷却跨轮累积修复（`AdaptiveDownloadTuner`，原 hold 恒顶 120s）· 设置页「屏蔽已拉黑 / 看完自动删除 / 网格默认(3列) / 夜间时段 HH:mm 校验」· 云同步入口 `runCatching`。详见 `升级日志/v2.5.7.md`。
**2026-12-08 补丁（已并入 v2.5.8，见上方条目）**：① `AdaptiveDownloadTuner` 天花板下限不再被强抬到 8 —— 新增 `MIN_CEILING_IMAGES = 1` 与 `floorFor(ceil) = minOf(FLOOR_IMAGES, ceil.coerceAtLeast(1))`，用户把并发设成 1/2/4 时按用户值压测（旧写法 `coerceIn(8, n)` 在天花板 < 8 时会抛 `IllegalArgumentException`）；② `DownloadManager.refreshConcurrency()` 的并发日志改打**真实生效值**：智能调速开启时打 `AdaptiveDownloadTuner.currentBooks.coerceIn(1, 6)`、关闭时打 `bookConcurrency`，并标注 `[智能调速生效]/[智能调速已关闭]`（旧日志只打用户设置值，与实际并发对不上）；③ 设置页夜间时段弹窗补 `HH:mm` 校验（`normalize()`：全角冒号 → 半角、去空格、`h 0..23` / `m 0..59`，非法输入红字提示且不落盘，起止相同也拦）。
2026-11-29 v2.5.6（触底自动加载 + 看完自动删除重实现 + 设置回显修复）〔2026-12-07 补记〕
- 搜索列表**触底自动加载更多**，保留 footer 手动按钮兜底（`SearchScreen.kt:180`）；屏蔽后的灰显 / 隐藏与历史「已隐藏」还原区在列表层落地。
- **整本看完自动删除**独立重实现（`reader_auto_delete_finished`）：停下载 → 删内容目录 → 级联清 DB，静默不退页（`ReaderViewModel.kt:109/148`）；与 v1.17.0 下线的旧机制不是同一套。
- **设置页回显修复**：配置键白名单漏列 8 个 → 已存值永远读不回，回显恒落在 fallback；补全后回显与功能一致（`SettingsViewModel.kt:62-70`）。
- 发版踩坑：`/api/apk/upload` 传 19 MB 包稳定 500 → 改走 `发布APK.ps1`（scp）；PS 5.1 下 `gradlew.bat 2>&1 | Select-String` 会把 WARNING 当错误中断。
  （详细：[升级日志/v2.5.6.md](09-归档/v01/升级日志/v2.5.6.md)）
2026-11-29 v2.5.5（恢复屏蔽 + 搜索历史软删除 + 看完判定修复）〔日期未留档，2026-12-07 补记〕
- **恢复「屏蔽」**（DB v15→v16）：`comics.blocked` 列 + `BookDao.observeBlockedIds/setBlocked`（只切标记不删账本行）；搜索长按封面屏蔽；设置 `hide_blocked_in_search` 三档 off/hide/gray，默认 hide。
- **搜索历史软删除**：`search_history.hidden` 列 + `hide/restore/observeHiddenAggregated/purgeHidden/clearAll`；历史 chip 长按软删，「已隐藏 N 条」可还原。
- **看完判定修复**：末页有的判「已看完」、有的判「没看完且不能继续翻」（`ReaderViewModel.kt:142`）。
  （详细：[升级日志/v2.5.5.md](09-归档/v01/升级日志/v2.5.5.md)）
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
- 顺带记录节点对比结论：官方硬编码 4 条（cdngwc.net/.cc/.club + cdnutc.me），我们动态配置 4 条（cdnhjk.net/cdnutc.cc/cdngwc.net/cdngwc.club），重合 2 条；详见 `09-归档/v01/_archive/2026-11-22归档/线路与CDN-最佳方案.md`（2026-11-22 归档；含 CDN 建连实测：jmapiproxy2.cc 659ms 明显快于 jmapiproxy1.cc 1301ms，但代码仍把后者排第一，待 P1 处理）。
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
  （详细：[升级日志/v2.0.8.md](09-归档/v01/升级日志/原文件/v2.0.8.md) ・ [v2.0.8 Release](https://github.com/chenxi101w/JM-Lite-Android/releases/tag/v2.0.8)）

2026-10-23 v2.0.7
- 首页头部按知识库里的首页布局记录重做：**删掉「首页」文字**，搜索框直接占标题位，右缘抵到下载按钮。
- 搜索栏外观按知识库里的搜索栏记录：56dp 高、24dp 圆角、1dp 描边（聚焦变 primary）、右侧 primary 搜索图标。
- 分类 chip 按知识库里的分类 chip 记录：20dp 圆角，选中 = primary 底 + onPrimary 字；未选中 = 透明底 + 1dp 描边。
- 底部导航按知识库里的底栏记录**简化**：通栏 surface + 8dp 阴影（去掉玻璃胶囊 / 上缘高光 / 描边阶梯），52dp 高、22dp 图标 + 12sp 文字，选中 primary 加粗。
  （详细：[升级日志/v2.0.7.md](09-归档/v01/升级日志/原文件/v2.0.7.md)）

2026-10-22 v2.0.6
- 接口语言 `lang=TW` → **`lang=CN`**（两处：主请求 / `chapter_view_template`），标签、标题等接口文本改回简体中文。
  （详细：[升级日志/v2.0.6.md](09-归档/v01/升级日志/原文件/v2.0.6.md)）

2026-10-22 v2.0.5
- **反转收放方向**（真机反馈）：下拉（`consumed.y > 0`）→ 拉出导航/搜索；上推（`consumed.y < 0`）→ 收起。阈值 20px / 8px。
- **收起后漫画区铺满整屏**：导航完全收起时释放底部留白（`derivedStateOf` 只在跨过 99.5% 时翻转，不逐帧重组）。
  （详细：[升级日志/v2.0.5.md](09-归档/v01/升级日志/原文件/v2.0.5.md)）

2026-10-22 v2.0.4
- 顶部头部与底部导航改为**共用一份收放进度**：同一方向、同一阈值、同一段动画。原先搜索页 6px / 底栏 48px 两套判定，手指一动顶部收了底栏不动。
- 收放方向明确：手指从下往上滑（列表向下滚）→ 收起；从上往下滑 → 拉出；收起阈值 20px、拉出 8px。
- 设置页也支持底部导航收放（原只有首页/书架）。
- 转场动画优化：详情页改「位移 + 淡入」共享轴（300/260ms），阅读器淡入 + 0.97→1 轻缩放。
- 搜索框占位文案改为「搜索漫画、作者或 JM 号」。
  （详细：[升级日志/v2.0.4.md](09-归档/v01/升级日志/原文件/v2.0.4.md)）

2026-10-22 v2.0.3
- 首页布局重做（用户反馈「搜索和分类布局反人类」）：搜索栏改为**常驻**（标题行下方），不再需要点右上角放大镜切换整行；标题行只保留「首页 + 下载」。
- 分类行保留一行 chip；排序按钮去掉胶囊底色，改成「最新 ∨」文字按钮，避免和分类 chip 混淆。
- 修复 2.0.2 遗留的裁切：移除 `bleedHorizontal`，标题 / 分类 / 图标 / 排序统一对齐 20dp。
- 头部高度：标题 64 + 搜索 64 + 分类 40（+ 排序面板 40），滚动时整块收放。
  （详细：[升级日志/v2.0.3.md](09-归档/v01/升级日志/原文件/v2.0.3.md)）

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
  （详细：[升级日志/v2.0.2.md](09-归档/v01/升级日志/原文件/v2.0.2.md)）

2026-10-22 v2.0.0
- 版本号 `v1.31.0(100)` → **`v2.0.0(200)`**：作为 v1.29~v1.31 三轮视觉/布局重构后的对外大版本。
- **Tab 回退修复**（工作区改动，代码注释标 v2.0.1，暂未单独升 versionCode）：从下载/详情等叠加页点「首页」会"点了没反应/叠页" → 改为 `popBackStack` 到起始目的地；VM 已提升到 NavHost 作用域，页面记忆不丢。
- 修构建阻断：AGP 9.x 对**中文路径**硬校验 → `gradle.properties` 增加 `android.overridePathCheck=true`（此前 CLI `assembleDebug` 直接 BUILD FAILED）；`assembleDebug` 实测通过，APK 19.7MB。
- 构建配置更正：JDK 用 `D:\App\Code\Android\jbr`；**不再使用 `--offline`**（当前 Gradle 9.7.1 / AGP 9.3.0 组合下离线会卡在 foojay 插件解析）。
- 文档对齐：`README.md` 重写为轻量版实际形态——删除完整版 v6.0.6 的推荐流 / 订阅 / 标签库 / 同义词 / Chaquopy / AGP 8.7 等过期描述。
- 清理：删除 `Navigation.kt` / `MainScaffold.kt` 中临时 `NavDiag` 日志；修复 `gradle.properties` 多条注释行丢失 `#` 的畸形写法。
  （详细：[升级日志/v2.0.0.md](09-归档/v01/升级日志/原文件/v2.0.0.md)）

2026-10-19 v1.31.0
- 布局骨架级重构（规范在 `09-归档/v01/_archive/2026-11-22归档/方案/20261019_布局重构规范.md`，2026-11-22 归档）：10 处文件变更，对齐知识库。
- 新增 `BackToTopButton`（40dp 圆形，fade+slide 220/160ms），已挂搜索/书架/详情/下载四页。
- 详情页重构：120×160 竖版封面、JmIdChip（复制+Toast）、简介 4 行收起+展开、「开始阅读·第N话」48dp 主按钮、章节行 Card→Surface(8dp)。
- 搜索页新增历史区块（既有 recentSearches Room 流纯 UI 消费）；书架标题头改网格首项随内容滚走；下载卡 Card→Surface(12dp)；设置页 AppHeader 改头行式（左对齐+版本号）。
- 底栏玻璃降级阶梯：API 33+ / 31–32 / <31 三档（tint/描边/高光按 API 递减）；Tab 文字 labelMedium(12sp)。
- 令牌扩展：JmSpace.pageLg=20dp；JmShape 增 thumb=8dp / categoryCard=14dp / chip20=20dp。
- 跳过项备案：底栏真实 blur（内容层避让栏后无内容，前置=内容延伸到栏下）、搜索历史清除按钮（需新增 DAO 方法）、下载卡小封面（Download 实体无 coverUrl）。
  （详细：[升级日志/v1.31.0.md](09-归档/v01/升级日志/原文件/v1.31.0.md)）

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
  （详细：[升级日志/v1.30.0.md](09-归档/v01/升级日志/原文件/v1.30.0.md)）

2026-10-18 v1.29.0
- 新增「冷白极简」主题（clean）并设为默认：surface 体系去粉调、改中性冷灰（修 UI 审查报告第 1 条最致命项）。
- 形状收敛：`JmShape`/`JmShapes` 从 9 档圆角收到 4 档（8/12/16/50%，弹层 28）。
- 间距归 4pt 网格：搜索栏 46→48、分类行 42→40、排序面板 44→40、chip 30→32；新增 `JmSpace` 令牌。
- 补按下态：分类 chip 缩放 0.96 + 底色加深；排序按钮加涟漪。
- 底栏去投影改 1dp 描边，边距 13/15→12/16，圆角 15→16。
- 新增开屏动画 `JmSplash`（Compose 实写）：图标卡片 360° 旋转 + 厚度 + 高光，2.4s 淡出。
- 修三处默认主题不一致（MainActivity=violet / SettingsViewModel=ink / ThemeState=violet）→ 统一 clean。
  （详细：[升级日志/v1.29.0.md](09-归档/v01/升级日志/原文件/v1.29.0.md)）

2026-10-16 v1.28.1
- v1.28.0 我按推测写了 md(总排名) / mv_m(月排名) / mv_w(周排名) —— 全是无效值。
- 【构建脚本】移除「编译后自动拷贝到共享 `apk/` 目录」的任务与 `finalizedBy` 挂钩（该目录已废弃删除，拷贝会在每次构建时把它重新创建出来）。APK 现在只留在标准位置 `app/build/outputs/apk/debug/`。**已真跑 `assembleDebug` 验证：BUILD SUCCESSFUL、退出码 0、`apk/` 未被重新创建。**
  （详细：[升级日志/v1.28.1.md](09-归档/v01/升级日志/原文件/v1.28.1.md)）

2026-10-16 v1.28.0
- 原实现用 M3 的 OutlinedTextField —— 它获得焦点时会画一圈主题色描边，
  （详细：[升级日志/v1.28.0.md](09-归档/v01/升级日志/原文件/v1.28.0.md)）

2026-10-16 v1.27.3
- 设置页顶部那个图标（SettingsScreen.AppHeader）原来是：
  （详细：[升级日志/v1.27.3.md](09-归档/v01/升级日志/原文件/v1.27.3.md)）

2026-10-16 v1.27.2
- 用户说知识库的底栏「会随滑动收起/出现」，我两次用「源码里没有」当证据否定它：
  （详细：[升级日志/v1.27.2.md](09-归档/v01/升级日志/原文件/v1.27.2.md)）

2026-10-16 v1.27.1
- v1.27.0 里底栏收放是这么做的：
  （详细：[升级日志/v1.27.1.md](09-归档/v01/升级日志/原文件/v1.27.1.md)）

2026-10-16 v1.27.0
- 用户反馈（原文）：
  （详细：[升级日志/v1.27.0.md](09-归档/v01/升级日志/原文件/v1.27.0.md)）

2026-10-15 v1.26.0
- 版本号：versionName 1.26.0 / versionCode 91
  （详细：[升级日志/v1.26.0.md](09-归档/v01/升级日志/原文件/v1.26.0.md)）

2026-10-15 v1.25.0
- 版本号：versionName 1.25.0 / versionCode 90
  （详细：[升级日志/v1.25.0.md](09-归档/v01/升级日志/原文件/v1.25.0.md)）

2026-10-16 v1.24.0
- 版本号：versionName 1.24.0 / versionCode 89
  （详细：[升级日志/v1.24.0.md](09-归档/v01/升级日志/原文件/v1.24.0.md)）

2026-10-15 v1.23.0
- 版本号：versionName 1.23.0 / versionCode 88
  （详细：[升级日志/v1.23.0.md](09-归档/v01/升级日志/原文件/v1.23.0.md)）

2026-10-15 v1.22.1
- 版本号：versionName 1.22.1 / versionCode 87
  （详细：[升级日志/v1.22.1.md](09-归档/v01/升级日志/原文件/v1.22.1.md)）

2026-10-15 v1.22.0
- 版本号：versionName 1.22.0 / versionCode 86
  （详细：[升级日志/v1.22.0.md](09-归档/v01/升级日志/原文件/v1.22.0.md)）

2026-10-15 v1.21.0
- 版本号：versionName 1.21.0 / versionCode 85
  （详细：[升级日志/v1.21.0.md](09-归档/v01/升级日志/原文件/v1.21.0.md)）

2026-10-15 v1.20.0
- 版本号：versionName 1.20.0 / versionCode 84
  （详细：[升级日志/v1.20.0.md](09-归档/v01/升级日志/原文件/v1.20.0.md)）

2026-10-15 v1.19.2
- 版本号：versionName 1.19.2 / versionCode 83
  （详细：[升级日志/v1.19.2.md](09-归档/v01/升级日志/原文件/v1.19.2.md)）

2026-10-15 v1.19.1
- 版本号：versionName 1.19.1 / versionCode 82
  （详细：[升级日志/v1.19.1.md](09-归档/v01/升级日志/原文件/v1.19.1.md)）

2026-10-15 v1.19.0
- 版本号：versionName 1.19.0 / versionCode 81
  （详细：[升级日志/v1.19.0.md](09-归档/v01/升级日志/原文件/v1.19.0.md)）

2026-10-15 v1.18.0
- 版本号：versionName 1.18.0 / versionCode 80
  （详细：[升级日志/v1.18.0.md](09-归档/v01/升级日志/原文件/v1.18.0.md)）

2026-10-15 v1.17.0
- 版本号：versionName 1.17.0 / versionCode 79
  （详细：[升级日志/v1.17.0.md](09-归档/v01/升级日志/原文件/v1.17.0.md)）

2026-10-15 v1.16.1
- 版本号：versionName 1.16.1 / versionCode 78
  （详细：[升级日志/v1.16.1.md](09-归档/v01/升级日志/原文件/v1.16.1.md)）

2026-10-14 v1.16.0
- 知识库的主题代码只有 3 个文件、全部黑白灰——它的"好看"不在颜色而在分层克制：
  （详细：[升级日志/v1.16.0.md](09-归档/v01/升级日志/原文件/v1.16.0.md)）

2026-10-14 v1.15.0
- - 书架删除（单本/批量）：从「彻底删除不可恢复」→「删本地内容并进回收站，可在回收站恢复或彻底删除」；
  （详细：[升级日志/v1.15.0.md](09-归档/v01/升级日志/原文件/v1.15.0.md)）

2026-10-14 v1.14.0
- 翻到第 N 页时，把 N+1 / N+2 页提前 enqueue 进 Coil 内存缓存（复用
  （详细：[升级日志/v1.14.0.md](09-归档/v01/升级日志/原文件/v1.14.0.md)）

2026-10-14 v1.13.0
- - 每本独立进度通知：第 X 张图 / 共 N 张的进度条，实时刷新（1s 轮询进度文件，与下载管理页同一真源）。
  （详细：[升级日志/v1.13.0.md](09-归档/v01/升级日志/原文件/v1.13.0.md)）

2026-10-08 v1.12.0
- books + comic_status + read_progress 三表合一为 comics 单表——一行 = 一本「看过的」漫画，
  （详细：[升级日志/v1.12.0.md](09-归档/v01/升级日志/原文件/v1.12.0.md)）

2026-10-08 v1.11.0
- - 长按卡片 → 进入多选模式（首本默认选中，卡片主色描边高亮）
  （详细：[升级日志/v1.11.0.md](09-归档/v01/升级日志/原文件/v1.11.0.md)）

2026-10-15 v1.10.0
- 设置 → 书架 → 云同步。开启后，把本地「看过的漫画」账本（comic_status 全集的 JM 号）与用户自己的阿里云 ECS 双向合并：
  （详细：[升级日志/v1.10.0.md](09-归档/v01/升级日志/原文件/v1.10.0.md)）

2026-10-08 v1.9.0
- 解扰要用的 num 由三个东西决定：(scramble_id, aid, 文件名stem)。
  （详细：[升级日志/v1.9.0.md](09-归档/v01/升级日志/原文件/v1.9.0.md)）

2026-10-06 v1.8.9
- 脚本 .workbuddy/tmp/bench_jm_dl2.py，30 张真实图（photoId=1477121），
  （详细：[升级日志/v1.8.9.md](09-归档/v01/升级日志/原文件/v1.8.9.md)）

2026-10-06 v1.8.8
- v1.8.3 我为了解决「速度读数跳动」，把速度算法从
  （详细：[升级日志/v1.8.8.md](09-归档/v01/升级日志/原文件/v1.8.8.md)）

2026-10-06 v1.8.7
- 用 pip install jmcomic 装回官方库（C:/Users/Administrator/.workbuddy/binaries/python/envs/default）实测：
  （详细：[升级日志/v1.8.7.md](09-归档/v01/升级日志/原文件/v1.8.7.md)）

2026-10-06 v1.8.6
  （详细：[升级日志/v1.8.6.md](09-归档/v01/升级日志/原文件/v1.8.6.md)）

2026-10-06 v1.8.5
- v1.8.4 我把「性能调优」和「逻辑修正」混在一版里一起发了。
  （详细：[升级日志/v1.8.5.md](09-归档/v01/升级日志/原文件/v1.8.5.md)）

2026-10-06 v1.8.4
- NativeAlbumDownloader.download() 里拉章节图片清单是一句串行 for：
  （详细：[升级日志/v1.8.4.md](09-归档/v01/升级日志/原文件/v1.8.4.md)）

2026-10-06 v1.2.7
- 版本号：versionName 1.2.7 / versionCode 22
  （详细：[升级日志/v1.2.7.md](09-归档/v01/升级日志/原文件/v1.2.7.md)）

2026-10-06 v1.2.6
- 版本号：versionName 1.2.6 / versionCode 21
  （详细：[升级日志/v1.2.6.md](09-归档/v01/升级日志/原文件/v1.2.6.md)）

2026-10-02 v1.2.5
- 版本号：versionName 1.2.5 / versionCode 20
  （详细：[升级日志/v1.2.5.md](09-归档/v01/升级日志/原文件/v1.2.5.md)）

2026-10-02 v1.2.4
- 版本号：versionName 1.2.4 / versionCode 19
  （详细：[升级日志/v1.2.4.md](09-归档/v01/升级日志/原文件/v1.2.4.md)）

2026-10-01 v1.2.3
- 版本号：versionName 1.2.3 / versionCode 18
  （详细：[升级日志/v1.2.3.md](09-归档/v01/升级日志/原文件/v1.2.3.md)）

2026-10-01 v1.2.2
- 版本号：versionName 1.2.2 / versionCode 17
  （详细：[升级日志/v1.2.2.md](09-归档/v01/升级日志/原文件/v1.2.2.md)）

2026-10-01 v1.2.1
- 版本号：versionName 1.2.1 / versionCode 16
  （详细：[升级日志/v1.2.1.md](09-归档/v01/升级日志/原文件/v1.2.1.md)）

2026-10-01 v1.2.0
- 版本号：versionName 1.2.0 / versionCode 15
  （详细：[升级日志/v1.2.0.md](09-归档/v01/升级日志/原文件/v1.2.0.md)）

2026-09-30 v1.1.9
- 版本号：versionName 1.1.9 / versionCode 14
  （详细：[升级日志/v1.1.9.md](09-归档/v01/升级日志/原文件/v1.1.9.md)）

2026-09-30 v1.1.7
- 版本号：versionName 1.1.7 / versionCode 10
  （详细：[升级日志/v1.1.7.md](09-归档/v01/升级日志/原文件/v1.1.7.md)）

2026-09-30 v1.1.5
- 版本号：versionName 1.1.5 / versionCode 8
  （详细：[升级日志/v1.1.5.md](09-归档/v01/升级日志/原文件/v1.1.5.md)）

2026-09-29 v1.1.3
- 版本号：versionName 1.1.3 / versionCode 6
  （详细：[升级日志/v1.1.3.md](09-归档/v01/升级日志/原文件/v1.1.3.md)）

2026-09-29 v1.1.1
- 版本号：versionName 1.1.1 / versionCode 4
  （详细：[升级日志/v1.1.1.md](09-归档/v01/升级日志/原文件/v1.1.1.md)）

2026-09-29 v1.1.0
- 版本号：versionName 1.1.0 / versionCode 3
  （详细：[升级日志/v1.1.0.md](09-归档/v01/升级日志/原文件/v1.1.0.md)）

2026-09-29 v1.0.0
- 版本号：versionName 1.0.0 / versionCode 1
  （详细：[升级日志/v1.0.0.md](09-归档/v01/升级日志/原文件/v1.0.0.md)）
---

## 附录 · 现行详版原文（v2.5.0 ~ v2.5.7）

> 2026-12-07 从 `docs-android-lite\升级日志\` 并入本文件，标题层级下移两级；原件冻结在 `09-归档\v01\升级日志\`。
> 缺口：v2.0.9 ~ v2.4.9 无详版（只有上方索引行）；v2.0.8 及更早原文在 `09-归档\v01\升级日志\`。

### v2.5.0 · 下载页 UI + 下载引擎全面优化

- 日期：2026-11-16
- versionCode：232 → **233**
- versionName：2.4.9 → **2.5.0**
- 构建：`assembleDebug` BUILD SUCCESSFUL（22s，2026-11-16 09:22），产物 app-debug.apk 19.07 MB
- 改动文件：5 个（+1844 / −371）

#### 为什么改

下载页此前只有一排平铺进度条：看不到排队/暂停/失败的区别，失败只能靠 Toast 一闪而过，重复点下载会重复回源拉章节清单，图片下载没有断点续传、429/403 直接判失败导致缺页，智能压测档位固定 30/60/100 会绕过设置页天花板把并发顶到 100（源站限流的主因）。

#### UI（DownloadsScreen.kt 465→1096、DownloadsViewModel.kt 190→379）

- 分段筛选：全部 / 进行中 / 完成 / 失败，chip 带实时计数，横向滚动。
- 总览条：整页总进度 + 「下载中 n · 排队 n · 暂停 n」+ 速度 / 剩余大小 / 预计剩余时间 / 已完成 x/y 张。只订阅 `vm.summary()`，页面主体仍只 collect `rows`，避免每秒进度把整页重组。
- 批量条：全部暂停 / 全部继续 / 清理已完成（无完成项时不显示清理）。
- 任务卡片：52×70 封面 + 标题 + 状态徽章 + ⋮ 菜单；作者·#标签行；章节 x/y、排队第 N 位、失败态「查看原因」+ 重试；完成但本地文件缺失时给警示行与「重新下载」。
- 状态徽章：下载中画 Canvas 进度环（遵循 JmDownloadIcons「下载中不画图标」）、排队三点、暂停双竖条、失败 Warning、完成 Check。
- 动画：进度条 6dp 胶囊 + 1500ms LinearEasing 扫光，clipRect 裁到已完成区间（遵循 JmMotion「LinearEasing 只允许下载进度条一处」）。
- 空态：Canvas 画的云 + 下落箭头 + 托盘 132dp 插画，未引新依赖。
- 交互：点按/长按卡片弹操作菜单；取消并删除内容 / 只删记录 / 清理已完成 / 清空历史 全部走 `showJmDialog` 二次确认。
- 暂停语义：DB 行写 `PAUSED`（DownloadManager 不认识该状态），继续时先回写 `QUEUED` 再 `redownload(force=true)`，不会漏恢复。

#### 引擎（NativeAlbumDownloader.kt +633、AdaptiveDownloadTuner.kt 重写 +159、DownloadManager.kt +124）

- **断点续传**：每张图先写 `{page}.part`，请求带 `Range: bytes=<have>-`；206 追加 + 用 `Content-Range` 的 `bytes a-b/total` 校验总长；200 视为服务端不支持 Range 整张重写；416 视为 `.part` 脏了删掉重下；长度不符也删。校验通过才 atomicMove 到最终名（解扰图先写 `.tmp` 再改名成 `.jpg`，避免扩展名与内容不符）。
- **重试与退避**：`MAX_IMAGE_ATTEMPTS=3`，`backoffMs(attempt) = (400ms << (attempt-1)).coerceAtMost(8000ms)` 叠 ±30% 抖动、下限 50ms；健康域名随机起点、逐个回退。
- **失败分类**：新增 `ImageFetchException(retryable, httpCode, message)`。可重试＝IO/超时/5xx/空响应/非图片；不可重试＝404/410/401/403 之外的非 429 4xx（fatal 直接抛，不占并发位空转）。
- **429/403 降速不再失败**：`onServerThrottle()` 叠临时软上限（当前×3/4，下限 4，维持 20s 与 Retry-After 取大）+ 通知调速器降档，然后按可重试退避重来。
- **并发闸门**：全局令牌 + 每本上限 `perBookLimit(global) = global / bookInFlight.size`，多本时下限 4；`acquireImgSlot/releaseImgSlot` 用 acquired 标志保证取消不漏许可。
- **压测不再越权**：`probeLevel(i)` = 天花板×(1/2, 3/4, 1) 并 coerce 到 [8, 天花板]（原来固定 30/60/100，天花板 24 时等于把并发顶到 100）。
- **限流反馈**：`onThrottle(kind, retryAfterSec)` 并发乘性减半（可跌破 8 到 4）、本数收回 1、中止压测、冷却 `30s×连续命中`（上限 120s，与 Retry-After 取大），冷却期内只记录不升档。
- **磁盘与清理**：落盘前 `sweepStaleParts()`（>30min 的 .part）+ `ensureDiskSpace()`（totalImages×1.5MB + 64MB 余量，不足抛中文错「存储空间不足：预计需要 XMB…当前可用 YMB」）；新增 public `sweepTempFiles(olderThanMs = STALE_PART_MS)`。
- **进度/ETA**：进度 JSON 新增 `etaSec`（只按「本次新下页数/本次耗时」算，续传时 done 是历史累计不能当速率）、`error`、`errorKind`、`mtime`。
- **取消语义修正**：单独 catch `CancellationException` 并 rethrow，不再被外层 Exception 吞成 FAILED。
- **幂等去重**：`enqueue` 内若 `!force && status=="DONE" && isAlbumContentPresent()` → 从 pending 摘掉、写事件日志、不入队；`downloadAlbumInternal` 同闸（`forcedRuns` 标记跨过 QUEUED 异步落库竞态）。
- **事件日志**：入队跳过 / 详情获取失败 / 落库开始 / 下载失败(带 reason) / 异常收官 / 取消 都写 `DownloadEventLog`。
- DB 的 `Download` 表**未改**（不加列、不加迁移）。

#### 真机待验证

1. 断点续传：下载中杀进程再进来，确认 `.part` 续上且不重下已完成页。
2. 429 场景：开高并发下载多本，确认降速重试不再缺页，且单本耗时变化可接受。
3. 重复点下载：已完结的书再点，确认不再产生任务、不重复回源。
4. 暂停/继续：暂停后杀进程重启，确认 PAUSED 行不被误续传（既有边界未改）。
5. 失败原因展示：需要 UI 读 `DownloadProgress.error`（Download 表无 error 列）。
6. 磁盘不足提示：可用空间 < 预计需求时，确认中文错提示出现且不留半成品。

#### 兼容性风险

- `enqueue` 对已完成书的静默跳过是**行为变更**：任何靠 enqueue 补漏的入口（导入、书架勾选）需改用 `redownload(force=true)`。
- 取消时进度文件写 `status=DOWNLOADING + error="已取消"`，不再是 FAILED。
- 下载中目录会有 `xxx.part`；任何遍历目录统计完成页/占用的代码要忽略 `.part`。
- 吞吐峰值可能低于此前「冲到 100 并发」，但不会被源站限流打回。

#### 顺带修复

- `gradle/wrapper/gradle-wrapper.properties` 被 NUL 段损坏（`distributionUrl` 在 `mirrors.cloud.ten` 后跟 `93 00`，gradlew 抛 URISyntaxException），已按原意重建（腾讯镜像 + networkTimeout + validateDistributionUrl）。

---

### v2.5.1 · 暂停跨进程生效 / 失败原因可见 / ETA 与总大小更准

- 日期：2026-11-16
- versionCode：233 → **234**　versionName：2.5.0 → **2.5.1**
- 构建：`assembleDebug` BUILD SUCCESSFUL（46s），app-debug.apk 19.07 MB
- 承接：[v2.5.0.md](09-归档/v01/升级日志/v2.5.0.md)（下载页 UI + 下载引擎重做）之后的第一轮补漏与精修

#### 一、后端（数据层）

##### 1. 暂停跨进程生效（真 bug）

**病**：v2.5.0 的暂停只写 DB 行 `status=PAUSED`，而 `DownloadManager.resumePendingDownloads()`
的续传真源是 `.jm_progress/{id}.json`（DB 行可能被「清空下载记录」删掉，所以当初才改成扫进度文件）。
结果是：**用户按了暂停 → 杀进程 → 重启 App → 这本自己又开始下**。

**修**：
- `NativeAlbumDownloader.markStatus(albumId, status, error, errorKind)`：外部可改写进度文件状态，
  只动状态类字段，`done/total/bytes` 原样保留（断点续传靠它们）。
- `DownloadManager.markStatus(...)`：进度文件 + DB 行**两处同时写**（只写文件则列表不更新，只写 DB 则重启复活）。
  经 `JmRepository.markDownloadStatus` 透传给界面层。
- `scanUnfinishedFromProgressFiles()` 跳过 `PAUSED`。
- `resumePendingDownloads()` 再加一道 DB 判据：`status==PAUSED` 的 id 从恢复列表剔除
  （旧版本暂停时只写了 DB，进度文件仍是 DOWNLOADING，光靠扫文件会漏）。
- 轮询循环里`prog.status == PAUSED` 直接跳过：不推进、不纠正、不报进度。

##### 2. 失败原因不再"只有一句下载失败"

界面侧判定（10 分钟无进展 / 一直没生成进度文件）现在也把原因写进进度文件：
- `"超过 10 分钟没有任何进展（进程被杀或网络卡死）"`
- `"一直没生成进度文件（下载没有真正开始，多为线路不可用）"`

进度文件是唯一原因真源（downloads 表刻意没有 error 列，不为一句提示再赌一次表迁移），
引擎侧的 `error/errorKind` 与界面侧的判定原因因此走同一条通道。

##### 3. `DownloadProgress.estTotalBytes`

进度文件只累计「已下字节」，没有总字节（按张下，总大小要全下完才知道）。
在数据层按「已下 + 已下平均页大小 × 剩余页数」估一次，界面直接显示「12.3 MB / 约 45 MB」。
放在数据层而不是界面：两处各算一遍，稍有改动就会互相矛盾。

#### 二、界面（下载页）

1. **失败卡片直接给原因**：`FAILED` 的说明行从「下载失败」改成 `失败：<进度文件里的 error>`（截 60 字）。
2. **「为什么失败？」弹窗给真实原因**：显示 `progress.error`，并按 `errorKind` 分三种口径——
   `fatal`（404/410/鉴权）明说重试大概没用、建议换源或删；`retryable` 说网络临时错、可断点续传；
   无 kind 时给通用三段。没留下原因时才退回原来那三条经验之谈。
3. **⚠ fatal 时按钮改文案**：「重试」→「仍然重试」，避免用户以为点了就能成。
4. **总大小 + 更准的 ETA**：下载中行显示「图片 137/800 · 2.1 MB/s · 12.3 MB / 约 45 MB · 约 3 分」；
   ETA 优先用引擎落盘的 `etaSec`（按「本次新下页数/本次耗时」，续传场景比 bytes/speed 准），
   `-1`（样本不足）时才退回界面自估。
5. **总览条 ETA 改为「各本 ETA 的最大值」**：多本并行时整体完成时间≈最慢那一本；
   原来的「总剩余/总速度」等价于假设串行，2 本各剩 10 分钟会显示 20 分钟。
6. **暂停卡片补字节**：「已暂停 · 已下 137/800 张 · 12.3 MB（点「继续」按断点接着下）」。

#### 三、验证

- `:app:compileDebugKotlin` BUILD SUCCESSFUL（50s）
- `assembleDebug` BUILD SUCCESSFUL（46s），`aapt2 dump badging` 回读 versionCode=234 / versionName=2.5.1
- 真机未验（设备当时未连接）

#### 四、真机待验证（承接 v2.5.0）

1. **暂停跨进程**：暂停一本 → 杀进程 → 重开 App → 确认它**不**自动开始，卡片仍是「已暂停」。
2. 暂停后「清空下载记录」再重启：此时 DB 判据没了，只剩进度文件的 PAUSED 兜底，也应当不续传。
3. 「为什么失败？」能看到真实原因；fatal 类的按钮显示「仍然重试」。
4. 总大小与 ETA 在小图多、大图多的两类书上都不离谱（估值，文案写「约」）。
5. 断点续传：下载中杀进程再进来，`.part` 续上且不重下已完成页（承接 v2.5.0）。

#### 五、兼容性

- `DownloadProgress` 新增 `estTotalBytes`（带默认值，位置构造仍合法）。
- `DownloadManager.markStatus` / `JmRepository.markDownloadStatus` 为新增公开方法，未删改任何既有签名。
- 进度文件可能被写成 `PAUSED`：任何按「status != DONE 即未完成」遍历的外部脚本要一并跳过 `PAUSED`。

---

### v2.5.2 · 章节级进度（下载中看得见「第几章 / 共几章」）

- 日期：2026-11-16　versionCode：234 → **235**　versionName：2.5.1 → **2.5.2**
- 构建：`assembleDebug` BUILD SUCCESSFUL
- 承接：[v2.5.1.md](09-归档/v01/升级日志/v2.5.1.md)

#### 为什么加

下载页此前只能报「图片 137/800」。用户对整本进度的直觉是**章节**，光给图片数他还要自己心算；
而 `finishDownload` 只在整本下完才把章节计数落库，所以下载过程中「章节 x/y」一直是 0，
界面只能干脆不显示。

#### 怎么实现的

下载是**跨章统一并发池**（v1.8.4 起，为消除「章末等最慢那张图」的 straggler），
根本没有"当前在第几章"这种串行概念。能如实给的只有「**已完成 x/N 章**」：

- 排任务时按章统计还差几张（`chapterRemaining: ConcurrentHashMap<chapterId, AtomicInteger>`）；
- 一张不少（续传时最常见）的章直接计入完成；
- 每张图成功 → 本章剩余原子减一，减到 0 就 `chaptersDone.incrementAndGet()`。
  24 路并发也不会数漏；计数只增不减，不会出现「3/30 → 2/30」的倒退。

进度文件新增两个字段 `chapters` / `chaptersTotal`（`writeProgress` 每秒落盘的、DONE、FAILED 三处都带上）。

#### 界面

- 下载中：`章节 3/30 · 图片 137/800 · 2.1 MB/s · 12.3 MB / 约 45 MB · 约 3 分`
- 进度文件还没报章节数时，退回 DB 行上的章节计数（只有整本下完才有值）。

#### 真机待验证

1. 多章本下载中，章节数是否单调递增、最终等于总章数。
2. 断点续传（已有若干章完整）时，章节数应**从已完成数起步**而不是 0。
3. 单章本：应显示「章节 0/1」到「1/1」，不该出现「章节 0/0」。

#### 兼容性

- 进度文件多两个键（旧版本读不到就当 0）；`DownloadProgress` 新增 `chapters/chaptersTotal`（带默认值，位置构造仍合法）。

---

### v2.5.3 · 更新通道修复（自签证书）+ 发版到服务器

- 日期：2026-11-16　versionCode：235 → **236**　versionName：2.5.2 → **2.5.3**
- 构建：`assembleRelease` BUILD SUCCESSFUL（1m54s），app-release.apk **1,921,460 B**
- sha256：`be40f9854dc8a6dfb21411082a9d3218415ff2644fe0e0726b06510cc8e23919`
- 已发布：`https://182.92.173.171/update/apk/jmlite-2.5.3.apk` + `jmlite.json`

#### 为什么之前「更新暂停了」

排查出**三处独立断点**，任何一处都足以让更新功能整体失效：

1. **服务器上根本没有 jmlite 的清单**：`/opt/apks/` 里只有 `kaoyan.json` 与 `studycenter.json`，
   `jmlite.json` 不存在 → `UpdateChecker.fromServer` 拿到 404，界面显示"没有找到更新信息"。
2. **服务器用自签证书**：`/opt/taoxin/tls/server.crt` 的 `subject == issuer == CN=182.92.173.171`，
   SAN 只有一个 IP。`curl` 严格校验直接 `SEC_E_UNTRUSTED_ROOT`。
   jmlite 的 `UpdateChecker.http()` 没有放宽校验（学习中心的同名方法里有），
   所以即使清单存在，握手也会抛异常 → 检查更新永远失败。
3. **安装包下载走系统 DownloadManager**：证书校验发生在系统进程里，应用侧无法放宽。
   即便检查通过，点「下载」也必然失败 —— 「检查得到、下不下来」这种最难查的形态。

#### 修了什么

##### 1. 应用侧（UpdateChecker.java）

- 新增 `relaxTlsIfSelfSigned(url)`：只在 `https` 且 host 是我们自己的 `182.92.173.171` 时放宽
  （TrustManager + HostnameVerifier），其它地址（GitHub 等）一律标准校验。
  与 `1-学习/学习中心/.../UpdateChecker.java` 的既有做法保持一致，不发明新约定。
- 清单拉取 `http()` 先调它。
- **安装包改为应用内下载**：新增 `downloadInto(...)`，用 `HttpsURLConnection` + 同一套放宽校验，
  先写 `.part` 再改名（避免半成品被"同版本且长度相等就直装"的短路误判成已下载），
  下载中实时更新进度条与 `x.x / y.y MB` 文本，完成即拉起安装器，失败把真实原因显示在弹窗里。
  原来的 `DownloadManager` 路径保留在代码里但不再调用。

##### 2. 服务器侧

- 上传 `jmlite-2.5.3.apk`（1,921,460 B）与 `jmlite.json` 到 `/opt/apks/`，`chmod 644`。
- 清单内容：`{"version":"2.5.3","code":236,"size":1921460,"url":"/update/apk/jmlite-2.5.3.apk","note":"…"}`
  —— `code` 用 APK 真实的 versionCode（236），不用版本名折算的 2005003：
  设备上装的是 232，`localCode` 读的是 package versionCode，两者必须同一种计数法才比得出来。

#### 验证（全部实测通过）

| 项 | 结果 |
|---|---|
| `curl -sk .../jmlite.json` | 200，Content-Length 339，`Cache-Control: no-store` |
| `curl -sk -r 0-1048575 .../jmlite-2.5.3.apk` | **206 Partial Content**（断点续传可用） |
| 整包下载后 sha256 | `be40f985…3919`，与本地构建**逐字节一致** |
| `aapt2 dump badging` | versionCode 236 / versionName 2.5.3 |

#### 4. 清单里的 code 必须是 versionName 折算（首发时踩了）

首发时把 `code` 写成了 APK 真实的 versionCode（236）。**这是错的**：
客户端 `UpdateChecker.check()` 比的是 `versionCode(localName(ctx))`，即 versionName 三段按 `*1000` 折算
（`2.5.3 → 2005003`），不是包的 versionCode。

拿 236 去比，本地 2.4.9 折算成 2004009 → `236 <= 2004009` → 客户端直接判定「已是最新」，
**更新弹窗永远不出现**。

已改为 `code=2005003`，并把折算逻辑写进 `E:\1-项目\0-服务器\ops\发布APK.ps1`（从 aapt2 读 versionName 后折算），
同时额外写 `apkCode` 字段存 APK 真实 versionCode（236）供排障。

清单最终形状（字段取自《安卓发版与更新规则》§6，只能加不能删）：

```json
{"ok":true,"app":"jmlite","version":"2.5.3","code":2005003,"name":"jmlite-2.5.3.apk",
 "size":1921460,"at":1794837906,"url":"/update/apk/jmlite-2.5.3.apk","note":"…","apkCode":236,"sha256":"…"}
```

同批还修掉的通道问题：

- **对外地址**：文档写的 `http://182.92.173.171:8000/apk/<名>` 实测不通（code=000），
  真实可用是 `https://182.92.173.171/update/apk/<名>`（nginx `location /update/apk/ { alias /opt/apks/; }`）。
- **「每晚 04:00 自动清理」不存在**：root 无 crontab、`/etc/cron.d` 无相关项、systemd 无 apk timer；
  裁剪只有手动接口 `POST /api/apk/prune`（默认 keep=3 / cap 512MB）。
- **服务器 446MB / 19 个 apk**，接近 512MB 上限（`/opt/apks` 19 个包，磁盘 40G 用 11G）。

#### 真机待验证

1. 设置 → 关于 → 检查更新：应弹「2.5.2 → 2.5.3」弹窗（当前装的是 2.4.9 的话显示 2.4.9 → 2.5.3）。
2. 点下载：进度条应连续走，结束后自动拉起安装器。
3. 安装完成后再次检查更新：应提示"已是最新"（`code` 236 不小于本地 236）。

#### 遗留 / 注意

- 自签证书是**全站性**问题：其它 App（kaoyan / studycenter / momo …）如果也走 https 且未放宽校验，
  同样会在这一步失败。逐个排查时优先看它们的 `UpdateChecker.http()` 有没有 trust 放宽。
- 旧版 2.4.9 装着的设备无法远程修（代码在旧包里），必须先手动装一次 2.5.3，之后更新链才自动可用。
- `/opt/apks/` 下仍留着 `jmlite-2.4.9.apk` 作为回滚点，别删。

---

### v2.5.4 · 更新通道修复 + 双页 UI 重构 + 开机动画

- 日期：2026-11-21　versionCode：236 → **237**　versionName：2.5.3 → **2.5.4**
- 构建：`assembleDebug` BUILD SUCCESSFUL（47s，0 错误；2 条 SettingsGroupScreen.kt 图标 deprecated warning）
- 产物：`app/build/outputs/apk/debug/app-debug.apk` **19,082,941 B**（发版时）；UI v3 视觉迭代后 19,201,714 B（2026-11-21 22:24）
- 发布：`https://182.92.173.171/update/apk/jmlite-2.5.4.apk` + `jmlite.json`（清单 code=2005004，Range 206，整包 sha256 一致）
- 真机：`adb install -r` Success（iQOO PD2417 / 10AEAD24TH000M1），232→237 / 2.4.9→2.5.4；nginx 日志出现 UA=UpdateChecker 的 200 请求

#### 为什么手机上报「没有找到更新信息」

根因不在服务器，在**手机实际装的是 2.4.9（versionCode=232）**：老版本没有有效 update_server，`UpdateChecker.fromServer()` 解析空返回 null → `check()` 弹「没有找到更新信息」（UpdateChecker.java:90 / 429-444）。nginx 日志里 jmlite.json 的请求全是测试机 curl/8.13.0，App 自己一次没请求。

#### 修了什么

##### 1. 更新通道接口（服务器侧）

- 根因：nginx `location /api/` 反代指向退役的 `127.0.0.1:8010`（study-backend 已停）；8000 是桃信老端口（服务没了，ufw 还开着）。**下载方向本来就通**，坏的只是上传/查询接口。
- 方案：不复活整个桃信，写轻量 FastAPI `apk_api.py` 复刻 upload/prune/list/latest，落位 `/opt/projects/0-服务器/apk/_tools/apk_api.py`，unit `apk-upload.service` active+enabled 监听 0.0.0.0:8000（复用桃信 venv，FastAPI 0.115.6 / uvicorn 0.34.0）；nginx `/api/` 由 8010 改 8000 后 reload。
- 数据目录 `/opt/projects/0-服务器/apk/`（与 `/update/apk/` alias 同目录），prune 每 app 留最新 2 个（R-58），upload 自动写 `<app>.json` 清单含 sha256，code 按 versionName 三段×1000 折算。
- 坑：① docstring 少一引号 + 中文句号 U+3002 触发 SyntaxError，改 `#` 注释；② nginx 改配置没 reload 导致 502，reload 后 latest=200；③ 8000 外网不通（安全组没放），必须走 443 反代 → `发安卓版.ps1` 默认地址改 https。
- 端到端验收：noauth=401 / auth upload 200 / https_upload=200 / https_manifest=200 / range=206。

##### 2. 双页 UI 重构（下载页 + 设置页）

- 设计：minimax M3.1-Flash 出方案（`E:/3-工具/一次性/2026-11/2026-11-21-JM双页UI重构/out/minimax-refactor-plan.md`，2038 行 / 18 个 kotlin 块），合规 0 硬编码色 / 0 坏圆角；只改 UI，不动 ViewModel。
- 落地：`ui/downloads/DownloadsScreen.kt`（→1447 行，保留 isActiveState/emptyTitleOf/StatusBadge/formatEta）、`ui/settings/SettingsScreen.kt`（→534 行）。构建改 Icons.Filled.List → `Icons.AutoMirrored.Filled.List`（MenuBook 同）解决解析失败。
- v2/v3 两轮视觉迭代（用户评「可以但离特别好还差很远」）：状态卡改统一 surfaceContainerLow + 3dp accent 线；chip 未选 surfaceContainerHigh、选中 Bold；清空按钮改胶囊 OutlinedButton + error 红；设置页 GroupCard 去描边改 tonalElevation，图标底改渐变，StorageMetric 三数字包 Surface。

##### 3. 开机动画「墨滴晕染·漫画开卷」

- 方案：minimax 出 `minimax-splash-animation.md`（577 行，5 个 kotlin 块，0 违规）；提取整块落地 `ui/splash/JmSplash.kt`（10726 B / 302 行 → 407 行）。
- 时长：DUR_MS=2400 + MainActivity 260ms 淡出 = **2.66s < 3s**（用户要求）。`assembleDebug` 通过。

#### 真机待验证

- 双页 UI + 开机动画：本机 adb 设备为一加 PCHM10（d910a70d）装不上（Failure [-99]），**未真机看过渲染**；按三阶段门禁仍需静态预览 → ui-tuner 调参 → 真机。发行版还原原型见 `E:/3-工具/一次性/2026-11/2026-11-21-JM双页UI重构/UI原型-发行版还原.html`。
- 更新通道：2.5.4 已装机并确认 App 自请求清单 200，但「老版本自动提示更新」链路未在 2.4.9 真机复现验证。

#### 关联

- 服务器服务卡：`/opt/projects/0-服务器/docs/服务-APK更新通道.md`、`服务地图.md`（在用 5 服务）
- 一次性脚本：`E:/3-工具/一次性/2026-11/2026-11-21-更新接口修复/`、`E:/3-工具/一次性/2026-11/2026-11-21-JM双页UI重构/`

---

### v2.5.5 · 恢复屏蔽 + 搜索历史软删除 + 看完判定修复

- 版本口径：本篇按代码内 `v2.5.5` 标记归集；服务器只留 `jmlite-2.5.6.apk` / `jmlite-2.5.7.apk`，**本版无独立发版记录**（可能为内部升号）
- 当前库真源：`android-lite/app/build.gradle.kts` = **v2.5.7（versionCode 239）**
- 代码落盘时间：文件 mtime 2026-12-06 20:35（SearchViewModel / JmRepository / AppDatabase 等）
- 已确认包含在已发版 2.5.7 包内：2026-12-07 clean 重建与服务器 `jmlite-2.5.7.apk` 的 `classes*.dex` / `resources.arsc` **SHA-256 逐条目一致**
- 本篇为**补记**（2026-12-07 整理），依据 = 代码注释标记 + DB 迁移 + DAO 定义，未做真机验证

#### 1. 恢复「屏蔽」功能（DB v15 → v16）

- 迁移 `AppDatabase.MIGRATION_15_16`：`comics ADD COLUMN blocked INTEGER NOT NULL DEFAULT 0`、`search_history ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0`；仅 ADD COLUMN，保留用户数据；**破坏性迁移仍禁用**（缺迁移直接抛异常）。
- `BookDao.observeBlockedIds()` / `setBlocked(id, blocked)`：只切标记，不删账本行 → 取消屏蔽后收藏、进度、下载记录都还在。
- 交互：搜索结果**长按封面** → 屏蔽 / 取消屏蔽（`SearchViewModel.toggleBlocked()`）。
- 设置项 `hide_blocked_in_search` 三档：`off` 不处理 / `hide` 隐藏 / `gray` 灰显，**默认 hide**（`ui/settings/SettingsGroupScreen.kt:236-240`、`SearchViewModel.kt:362`）。
- 过滤统一走 `ContentFilter`（`data/repository/ContentFilter.kt:17`）：`hide` = 从列表丢弃，`gray` = 保留但标记灰显。

#### 2. 搜索历史软删除（删了能还原）

- `SearchHistory` 加 `hidden` 列（`data/local/Entities.kt:94`）；`getAggregated` / `observeAggregated` 都加 `WHERE hidden = 0`。
- 新增 DAO：`hide()` 软删、`restore()` 还原、`observeHiddenAggregated()` 取已隐藏列表、`purgeHidden()` 清隐藏、`clearAll()` 清全部（`AppDatabase.kt` v2.5.5 段）。
- UI：历史 chip 长按 → 软删除，落到下方「已隐藏 N 条」展开区，可单条还原或彻底清空（`ui/search/SearchPanels.kt:235/245`）。

#### 3. 阅读「看完」判定修复

- 现象：同一本书，有的翻到最后一页显示「已看完」，有的显示「没看完」且**不能再往下翻**。
- 修复位置：`ui/reader/ReaderViewModel.kt:142`（v2.5.5 注释段），统一末页判定口径。

#### 真机待验证

- 长按屏蔽 → 列表按设置隐藏/灰显；取消屏蔽后账本数据完整。
- 历史长按软删 → 已隐藏区出现 → 还原回来顺序正确；「清空隐藏记录」后不可恢复符合预期。
- 读完一本 → 判定与能否继续翻页一致（故障机型上复现原现象再验）。

#### 关联

- CHANGELOG：`android-lite/CHANGELOG.md`（2026-12-07 补记一条索引）
- DB 版本：15 → 16（`AppDatabase.kt` `@Database(version = 16)`）

---

### v2.5.6 · 触底自动加载 + 看完自动删除（重实现）+ 设置回显修复 + 发版踩坑

- 发布：服务器 `E:\1-项目\0-服务器\apk\jmlite\jmlite-2.5.6.apk`（18.21 MB，2026-11-29 15:36 落盘）
- 当前库真源：`android-lite/app/build.gradle.kts` = **v2.5.7（versionCode 239）**
- 已确认包含在已发版 2.5.7 包内：2026-12-07 clean 重建与服务器 `jmlite-2.5.7.apk` 的 `classes*.dex` / `resources.arsc` **SHA-256 逐条目一致**；服务器同时留有 `jmlite-2.5.6.apk`（18.21 MB，2026-11-29 15:36）
- 本篇为**补记**（2026-12-07 整理），依据 = 代码注释标记 + 发版经验卡；未做真机验证

#### 1. 搜索触底自动加载更多

- `ui/search/SearchScreen.kt:180`：列表触底自动请求下一页，**保留 footer 手动「加载更多」按钮兜底**（自动加载失败/无更多时不至于卡死）。

#### 2. 屏蔽 / 历史软删除的列表层落地

- 长按封面屏蔽后，列表按 `hide_blocked_in_search` 灰显或隐藏数据源（`SearchScreen.kt:338/448`）。
- 历史「已隐藏」还原区接上数据源（`SearchScreen.kt:340/511`、`SearchPanels.kt:172`）。

#### 3. 整本看完自动删除（独立重实现）

- 开关：`reader_auto_delete_finished`，设置 → 阅读 里有「看完自动删除」SwitchRow（`SettingsGroupScreen.kt:269-272`）。
- 行为：整本看完后静默执行「停下载 → 删内容目录 → 级联清 DB」，**不退页**（`ui/reader/ReaderViewModel.kt:109/148`）。
- ⚠️ 与 v1.17.0 下线的旧机制（延迟 + 重入取消那套，随回收站下线）**不是同一套**，配置键仍在用（`ConfigManager.kt:54-57` 注释已澄清）。

#### 4. 设置页回显修复（白名单漏键）

- 根因：`SettingsViewModel` 的配置键白名单漏列 8 个 UI 已在读写的键 → `load()/refreshConfig()` 过滤后永远读不到 DB 里已存的值，回显恒落在 UI fallback。
- 补全：`home_categories`、`category_bar_behavior`、`search_columns`、`card_style`、`hide_blocked_in_search`、`reader_immersive`、`reader_auto_delete_finished`、`book_download_concurrency`（`SettingsViewModel.kt:62-70`）。

#### 5. 发版踩坑（详见经验卡）

- `/api/apk/upload` 传 19 MB APK 稳定 500 → 发版改走 `E:\1-项目\0-服务器\ops\发布APK.ps1`（scp）。
- PS 5.1 下 `gradlew.bat 2>&1 | Select-String` 会把 gradle 的 stderr WARNING 当错误中断，**构建成功也误判失败**；且管道后 `$LASTEXITCODE` 不可信。
- 原文：`android-lite/docs/lessons/20261129-发版upload500与PS51坑.md`

#### 真机待验证

- 搜索连续下滑：自动加载不重复页、不跳页；断网失败后可手动重试。
- 屏蔽后灰显/隐藏即时生效；设置切档后已渲染列表同步变化。
- 「看完自动删除」开启后读完一本：本地目录被清、书架上状态正确、**阅读器不闪退不退回**。

#### 关联

- CHANGELOG：`android-lite/CHANGELOG.md`（2026-12-07 补记一条索引）
- 经验卡：`android-lite/docs/lessons/20261129-发版upload500与PS51坑.md`

---

### v2.5.7 · 设置页底栏「拉不回来」修复（+ 2026-12-06 未发版补丁）

- 发布：2026-11-29 22:45，服务器 `jmlite-2.5.7.apk`
  - 清单 `jmlite.json`：`code=2005007` `apkCode=239` `size=19,099,325 B` `sha256=68b1446e0b83d3f7bf1881bf2a314564b168143bf00acbf52b8a712a7ec17ef0`
  - 发版备注：「设置页不再隐藏底栏（下滑收起后拉不回来的 bug 修复）；收放留白恒定 + overscroll 保底拉出」
- 当前库真源：`android-lite/app/build.gradle.kts` = **v2.5.7（versionCode 239）**

#### 1. 设置页不再参与底栏收放

- 用户实测：设置页稍微下滑底栏就滑出屏幕，之后怎么拉都不回来。
- 改动：`MainScaffold.barCollapsible` 去掉 `Routes.SETTINGS`（`ui/MainScaffold.kt:143`）。

#### 2. 自锁根因与修法

- 根因是**自锁**：底栏收起时 `LocalBottomBarInset` 从 56dp 掉到 0，把页面唯一可滚动的余量一起收掉 → 内容刚好铺满时再也滚不动 → 下拉不产生 `consumed` → `acc` 永远到不了 +20px 阈值。
- 修法：删掉 `navFullyHidden`，**底部留白恒定**（`MainScaffold.kt:156`）。
- 补一道保底：overscroll 的 `available.y > 0` 也算「拉出」，首页 / 书架同样受益（`MainScaffold.kt:232`）。

#### 3. 本版其余内容（2026-12-06 文件核对，均已含在 2.5.7 发布包内）

| 项 | 改动 | 依据 |
|---|---|---|
| 下载限流冷却 | `AdaptiveDownloadTuner` 冷却已过就清 `throttleHits` / `throttleUntilMs`；`onThrottle` 距上次冷却已恢复则重计连续命中；`curImages` / `throttleUntilMs` 加 `@Volatile`。修掉「连续命中跨轮累积 → hold 恒顶 120s」 | `data/repository/AdaptiveDownloadTuner.kt` |
| 调度日志口径 | `DownloadManager` 日志 `active=…/$bookConcurrency` → `active=…/$cap` | `data/repository/DownloadManager.kt` |
| 注释澄清 | `ConfigManager` 注明 `reader_auto_delete_finished` 是 v2.5.6 独立重实现、仍在用 | `data/repository/ConfigManager.kt:54-57` |
| 设置页 | 网格密度加「默认(3列)」（`search_columns=0`）、「屏蔽已拉黑」三档、「看完自动删除」开关、夜间时段 `HH:mm` 合法性校验 | `ui/settings/SettingsGroupScreen.kt` |
| 设置 ViewModel | 云同步 4 个入口 `runCatching` 包裹，异常不再打断设置页；`syncNow()` 双层 Result 展平 | `ui/settings/SettingsViewModel.kt` |

> 2026-12-06 这批文件 mtime 变动**不是新增补丁**：2026-12-07 clean 重建后，与服务器已发 `jmlite-2.5.7.apk` 逐条目比对 `classes.dex` / `classes2.dex` / `classes3.dex` / `AndroidManifest.xml` / `resources.arsc` **SHA-256 全部一致**，说明工作区代码 = 已发版 2.5.7。

#### 构建

- 2026-12-07 22:28 `.\gradlew.bat clean :app:assembleDebug --console=plain` → **BUILD SUCCESSFUL in 1m 23s**（41 tasks：36 executed / 5 from cache，0 错误）
- 产物：`app/build/outputs/apk/debug/app-debug.apk` **19,099,325 B**，sha256 `7F4734AF735D90CFB71DFA82E7EA0BC0E40E620A85C33D6CCCA77902BA4C8019`
- 与服务器 2.5.7 包（19,099,325 B / sha256 `68b1446e…`）**同尺寸、逐条目哈希一致**；整包 sha256 不同仅因 zip 条目时间戳与被覆盖签名块。
- 构建日志：`E:\4-存档\_scratch\jmlite-build-20261207.log`
- 备注：2026-12-06 21:23 曾产出过一版约 19.5 MB 的包（已被本次 clean 构建覆盖，构件无留存），与服务器包不一致，原因未查；以本次 clean 重建 + 条目哈希对照为准。

#### 真机待验证

- 设置页任意滑动底栏都不动；首页 / 书架下滑收起后上滑能拉回；书架内容很少时底栏也不消失。
- 屏蔽已拉黑 / 看完自动删除 / 网格默认 3 列三个新设置项：切换后立即生效、杀进程重进仍保留。
- 下载限流：连续触发限流后恢复，并发不再长时间卡在最低档（看 logcat 的调速日志）。

---

