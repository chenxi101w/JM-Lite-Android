# Compose 里用 BlendMode.DstIn 做渐隐，在部分国产 ROM 上会整块变黑

**日期**：2026-10-25　**项目**：JM 阅读器轻量版（关于页 AuroraHero 卡片）

## 现象

关于页顶部那个 3D 转台卡：
- 图标底下多出一块**纯黑方块**（用户原话："下面居然还有一个黑色的图片"）；
- 图标周围有一圈**裁不干净的白边**。

## 根因（两个独立问题，叠在一个卡片上）

### ① 黑块 = DstIn 在 graphicsLayer 隔离层里失效

倒影原来是这么写的：

```kotlin
Image(
    painter = icon,
    modifier = Modifier
        .graphicsLayer { rotationY = turn * 360f; scaleY = -1f }
        .drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(listOf(White.copy(alpha = .38f), Transparent)),
                     blendMode = BlendMode.DstIn)
        }
)
```

`DstIn` 拿 destination 的 alpha 去乘 source 的 alpha，但 `graphicsLayer` 建立的是**隔离层**，
`drawWithContent` 里的 drawRect 实际和**父级**内容混合，结果整块 alpha 被清成不透明黑。

改成不依赖任何 blend mode 的写法：

```kotlin
.graphicsLayer {
    transformOrigin = TransformOrigin(0.5f, 0f)   // 以顶边为轴翻转，紧贴图标下沿
    rotationY = turn * 360f
    scaleY = -1f
    alpha = 0.5f                                   // 透明度走图层 alpha
}
```

### ② 白边 + 文字被裁 = 卡片高度写死

`height(206.dp)` 装不下 图标84 + 倒影35 + 标题30 + 副标题16 + 药丸24 + 留白32（≈239dp），
`Column` 居中后**上下同时溢出**：标题/副标题/版本药丸全被裁，只剩图标；
而图标底下的空白正好接住倒影，视觉上就成了"一个浮空的黑图片 + 一圈白卡"。

修法：**高度交给内容**，背景层用 `matchParentSize()`（`fillMaxSize()` 在 wrap 高度下会塌成 0）。

```kotlin
Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
    Box(Modifier.matchParentSize().blur(60.dp)) { /* 色块 */ }
    Column(Modifier.fillMaxWidth().padding(...)) { /* 图标 + 倒影 + 文案 */ }
}
```

## 验证

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.example.jmreader/.MainActivity
# 设置 → 关于，截图对比
```

修复后：图标无白边、无黑块，标题/副标题/版本药丸全部显示（v2.2.8 / build 215）。

## 记住

1. **不要用 BlendMode.DstIn 做渐隐**，尤其在 `graphicsLayer` 内 —— 改用图层 alpha 或直接叠加背景渐变遮罩。
2. **固定高度 + Column 居中 = 静默裁切**。内容会变的卡片一律 wrap 高度。
3. 排查这类"多了块黑的/少了块白的"，先算一遍子项高度总和 vs 容器高度。
