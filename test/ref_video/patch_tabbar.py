import io

PATH = r"D:\code\CODE\AI-Android\game\JM\app\src\main\java\com\example\jmcomicreader\ui\MainScaffold.kt"
with io.open(PATH, encoding="utf-8") as f:
    lines = f.readlines()

# 定位 CompactTabBar 的 KDoc 起点（第 340 行 1-based -> index 339）
start = None
for i, l in enumerate(lines):
    if l.strip().startswith("* 底部导航栏（"):
        start = i - 1          # 上一行的 /**
        break
assert start is not None, "找不到 KDoc 起点"
# 函数体结束：从 start 起找到第一个单独成行的 "}"（函数结尾）
end = None
for j in range(start, len(lines)):
    if lines[j].rstrip("\n") == "}":
        end = j
        break
assert end is not None, "找不到函数结尾"
print("替换行区间:", start + 1, "..", end + 1)

NEW = '''/**
 * 底部导航栏（v1.22.1 抽出；v1.27.2 按**录屏实测**重做为悬浮胶囊）。
 *
 * ── 尺寸来源 ───────────────────────────────────────────────────────
 * 参考实现被加固（`dev.mocika.shield`），源码拿不到，所以改成**从录屏里量**。
 * 用户录屏 576×1280 ↔ 真机 1080×2400（系数 0.625 px→dp，density=3）。实测：
 *
 * | 项 | 录屏像素 | 换算 |
 * |---|---|---|
 * | 胶囊高 | 90 | **56dp** |
 * | 左/右边距 | 23.5 | **15dp** |
 * | 距屏幕底 | 23 | **约 14dp**（浮在手势条上方） |
 * | 图标 ink | 26×23 / 29×29 | **约 22~24dp** |
 * | 文字单字 | 15~17 | **约 11sp** |
 * | 图标↔文字间距 | 15 | **约 5dp** |
 * | 三项中心 | x=112/288/466 | 等宽各 110dp |
 *
 * ── 与 v1.27.0/1.27.1 的两处结构性修正 ─────────────────────────────
 *  1. **通栏 → 悬浮胶囊**。原来是 `fillMaxWidth` 的白条贴屏幕底；
 *     实测参考是**左右各留 15dp、大圆角、带阴影、浮在内容之上**的胶囊。
 *  2. **竖排 → 横排**。实测参考是「图标 + 文字横排」。
 *     （v1.27.0 我按「字比图标小」的诉求改成竖排，方向是错的 ——
 *      参考本来就是横排，字只是比图标小一号。）
 *
 * 配色也从「每个 Tab 一个渐变色」回到参考实现的**单色**：
 * 选中 = `onSurface`（近黑，SemiBold），未选中 = `onSurfaceVariant`（灰）。
 *
 * ── 收放 ───────────────────────────────────────────────────────
 * ⚠️ v1.27.0 用 `height(52dp × expand)` 把栏连**点击区**一起压成 0 高，
 * 用户反馈「把导航栏搞小的点不了」；v1.27.1 改成整条平移滑出，修好了。
 * 本版继续沿用**平移**：栏自身尺寸恒定，收起 = 平移出屏幕外。
 * 本组件不管收放，只暴露 [modifier]，由 [MainScaffold] 统一驱动。
 */
@Composable
fun CompactTabBar(
    currentRoute: String,
    nav: NavController,
    modifier: Modifier = Modifier,
) {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 15.dp, end = 15.dp, bottom = navBarBottom + 10.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp),
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (r in TopLevelRoute.values()) {
                val selected = currentRoute == r.route
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (!selected) {
                                // popUpTo 到**起始目的地**（书架）：用根图 id 会在当前页是
                                // 普通目的地时把整张返回栈清掉 → 点了没反应（v1.7.5 的教训）
                                nav.navigate(r.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // 横排：图标 + 文字（与参考实现一致）
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = if (selected) r.icon else r.iconIdle,
                            contentDescription = r.label,
                            tint = if (selected) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = r.label,
                            fontSize = 11.sp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}
'''

lines[start:end + 1] = [NEW]
with io.open(PATH, "w", encoding="utf-8", newline="\n") as f:
    f.writelines(lines)
print("已替换")
