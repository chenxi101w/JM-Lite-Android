# 20261212 · Compose Canvas draw lambda 内读 MaterialTheme 颜色导致编译失败

## 现象
下载页 UI 优化（`StatusBadge` 三通道改造）后，`clean assembleDebug` 在 `:app:compileDebugKotlin` 失败：

```
e: .../ui/downloads/DownloadsScreen.kt:1485:43 @Composable invocations can only happen
   from the context of a @Composable function
```

报错行是 `Canvas(Modifier.size(18.dp)) { ... drawArc(color = MaterialTheme.colorScheme.outlineVariant, ...) }` 里的 `MaterialTheme.colorScheme`。

## 根因
`Canvas` 的 draw lambda 是 `DrawScope.() -> Unit`，**不是 @Composable 上下文**。`MaterialTheme.colorScheme` 是通过 `CompositionLocal` 取值的 @Composable 读，只能在 composable 函数体里读，不能进 draw lambda。第一处 `drawArc` 直接读了 `MaterialTheme.colorScheme.outlineVariant` 触发编译期检查。

## 解法
在 `StatusBadge`（@Composable 函数体）顶部先把颜色读成普通局部变量，再在 draw lambda 里引用该变量：

```kotlin
private fun StatusBadge(status: String, fraction: Float) {
    val ringTrack = MaterialTheme.colorScheme.outlineVariant  // ← 在 composable 上下文读好
    ...
    Canvas(Modifier.size(18.dp)) {
        drawArc(color = ringTrack, ...)   // ← lambda 内只用变量
    }
}
```

## 证据
- 出错构建：`$env:JAVA_HOME="D:\App\Code\Android\jbr"; .\gradlew.bat clean :app:assembleDebug` → BUILD FAILED in 41s，错误如上。
- 修复后构建：`.\gradlew.bat :app:assembleDebug` → BUILD SUCCESSFUL in 1m 4s（40 tasks: 9 executed, 31 up-to-date）。

## 教训
凡是把 `MaterialTheme.colorScheme.*` / `MaterialTheme.typography.*` 塞进 `Canvas{}` / `drawBehind{}` / 任何非 composable lambda 的地方，一律先提到外层 val。同理适用于 `Brush`/`Color` 等依赖主题的读法。
