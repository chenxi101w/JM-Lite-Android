# v2.0.8 发布预览图渲染（WPF 离屏渲染，输出 PNG）
# 用法：powershell -STA -File tools\preview\render-v2.0.8.ps1
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName PresentationFramework
Add-Type -AssemblyName PresentationCore
Add-Type -AssemblyName WindowsBase

$out = 'D:\code\02-游戏漫画\Android-JM-Lite\docs\preview\v2.0.8-preview.png'
New-Item -ItemType Directory -Force -Path (Split-Path $out) | Out-Null

$W = 1600; $H = 900

function Solid([string]$hex, [double]$alpha = 1.0) {
    $c = [Windows.Media.ColorConverter]::ConvertFromString($hex)
    $c = [Windows.Media.Color]::FromArgb(
        [byte]([math]::Round(255 * [math]::Min(1, [math]::Max(0, $alpha)))),
        $c.R, $c.G, $c.B)
    return [Windows.Media.SolidColorBrush]::new($c)
}

function Linear([object[]]$stops, [double]$x1 = 0, [double]$y1 = 0, [double]$x2 = 0, [double]$y2 = 1) {
    $b = [Windows.Media.LinearGradientBrush]::new()
    $b.StartPoint = [Windows.Point]::new($x1, $y1)
    $b.EndPoint = [Windows.Point]::new($x2, $y2)
    foreach ($s in $stops) {
        $c = $s[0]
        if ($c -is [Windows.Media.SolidColorBrush]) { $c = $c.Color }
        $b.GradientStops.Add([Windows.Media.GradientStop]::new($c, [double]$s[1]))
    }
    return $b
}

function Radial([object[]]$stops) {
    $b = [Windows.Media.RadialGradientBrush]::new()
    $b.Center = [Windows.Point]::new(0.5, 0.5)
    $b.GradientOrigin = [Windows.Point]::new(0.5, 0.5)
    foreach ($s in $stops) {
        $c = $s[0]
        if ($c -is [Windows.Media.SolidColorBrush]) { $c = $c.Color }
        $b.GradientStops.Add([Windows.Media.GradientStop]::new($c, [double]$s[1]))
    }
    return $b
}

function Text($canvas, [string]$text, [double]$x, [double]$y, [double]$size,
    $brush, [string]$weight = 'Normal', [string]$font = 'Microsoft YaHei UI') {
    $t = [Windows.Controls.TextBlock]::new()
    $t.Text = $text
    $t.FontSize = $size
    $t.FontFamily = [Windows.Media.FontFamily]::new($font)
    $t.FontWeight = [Windows.FontWeights]::$weight
    $t.Foreground = $brush
    [Windows.Controls.Canvas]::SetLeft($t, $x)
    [Windows.Controls.Canvas]::SetTop($t, $y)
    $canvas.Children.Add($t) | Out-Null
    return $t
}

function Glyph($canvas, [int]$code, [double]$x, [double]$y, [double]$size, $brush) {
    return Text $canvas ([string][char]$code) $x $y $size $brush 'Normal' 'Segoe MDL2 Assets'
}

function Round($canvas, [double]$x, [double]$y, [double]$w, [double]$h, [double]$r,
    $bg, $stroke = $null, [double]$sw = 0) {
    $b = [Windows.Controls.Border]::new()
    $b.Width = $w; $b.Height = $h
    $b.CornerRadius = [Windows.CornerRadius]::new($r)
    $b.Background = $bg
    if ($null -ne $stroke) {
        $b.BorderBrush = $stroke
        $b.BorderThickness = [Windows.Thickness]::new($sw)
    }
    [Windows.Controls.Canvas]::SetLeft($b, $x)
    [Windows.Controls.Canvas]::SetTop($b, $y)
    $canvas.Children.Add($b) | Out-Null
    return $b
}

function Ellipse($canvas, [double]$x, [double]$y, [double]$w, [double]$h, $fill) {
    $e = [Windows.Shapes.Ellipse]::new()
    $e.Width = $w; $e.Height = $h
    $e.Fill = $fill
    [Windows.Controls.Canvas]::SetLeft($e, $x)
    [Windows.Controls.Canvas]::SetTop($e, $y)
    $canvas.Children.Add($e) | Out-Null
    return $e
}

$root = [Windows.Controls.Canvas]::new()
$root.Width = $W; $root.Height = $H
$root.Background = Solid '#120F17'

# ── 背景光晕 ────────────────────────────────────────────────
Ellipse $root -180 -260 1000 1000 (Radial @(
        @((Solid '#6C5CE7' 0.42), 0.0), @((Solid '#6C5CE7' 0.0), 1.0))) | Out-Null
Ellipse $root 860 430 1100 950 (Radial @(
        @((Solid '#00A896' 0.30), 0.0), @((Solid '#00A896' 0.0), 1.0))) | Out-Null
Ellipse $root 220 620 820 620 (Radial @(
        @((Solid '#E08A2E' 0.16), 0.0), @((Solid '#E08A2E' 0.0), 1.0))) | Out-Null

# ── 左侧文案 ────────────────────────────────────────────────
$badge = Round $root 90 118 216 36 18 (Solid '#FFFFFF' 0.06) (Solid '#FFFFFF' 0.16) 1
Text $root 'ANDROID · v2.0.8' 110 126 13 (Solid '#CFC8E0') 'SemiBold' | Out-Null

Text $root 'JM Lite' 86 168 88 (Linear @(
        @((Solid '#FFFFFF'), 0.0), @((Solid '#C9BFFF'), 0.55), @((Solid '#7FE7D4'), 1.0)
    ) 0 0 1 1) 'Bold' | Out-Null

Text $root '变阻器导航 · 彩色玻璃' 90 294 36 (Linear @(
        @((Solid '#B7A8FF'), 0.0), @((Solid '#2EE6C8'), 1.0)
    ) 0 0 1 0) 'SemiBold' | Out-Null

Text $root '48dp 悬浮胶囊，滑块 1:1 跟手、松手自动吸附。' 90 356 20 (Solid '#B9B3C7') | Out-Null

$bullets = @(
    @('拖动跟手，跨档轻震，松手 spring 吸附', '#9B8CFF'),
    @('点击 Tab 平滑滑入，导航可整体上滑收起', '#2EE6C8'),
    @('四套风格：设置切换，长按导航循环', '#FFB566')
)
$by = 410
foreach ($b in $bullets) {
    Ellipse $root 92 ($by + 8) 9 9 (Solid $b[1]) | Out-Null
    Text $root $b[0] 114 $by 20 (Solid '#D8D3E4') | Out-Null
    $by += 42
}

# ── 四套风格小卡 ────────────────────────────────────────────
function StyleCard([double]$x, [double]$y, [string]$label, [string]$hex,
    [string]$pillBg1, [string]$pillBg2, [string]$knobHex,
    [string]$pillBorder, [string]$dotHex) {
    Round $root $x $y 292 66 18 (Solid '#FFFFFF' 0.05) (Solid '#FFFFFF' 0.12) 1 | Out-Null
    $pill = Round $root ($x + 12) ($y + 12) 104 42 21 (Linear @(
            @((Solid $pillBg1), 0.0), @((Solid $pillBg2), 1.0)
        )) (Solid $pillBorder 0.55) 1
    # 三段小点
    foreach ($i in 0..2) {
        Ellipse $root ($x + 30 + $i * 26) ($y + 31) 4 4 (Solid $dotHex 0.42) | Out-Null
    }
    # 滑块
    $knob = Round $root ($x + 16) ($y + 17) 34 32 16 (Linear @(
            @((Solid $knobHex 0.92), 0.0), @((Solid $knobHex 0.55), 1.0)
        )) (Solid $knobHex 0.80) 1
    $knob.Effect = [Windows.Media.Effects.DropShadowEffect]::new()
    $knob.Effect.Color = [Windows.Media.ColorConverter]::ConvertFromString($knobHex)
    $knob.Effect.BlurRadius = 16
    $knob.Effect.ShadowDepth = 0
    $knob.Effect.Opacity = 0.55
    Text $root $label ($x + 130) ($y + 20) 19 (Solid '#EDE9F5') 'SemiBold' | Out-Null
}

StyleCard 90 552 '极光彩玻' '#9B8CFF' '#F1ECFF' '#DCD3FF' '#6152E0' '#9B8CFF' '#4A4455'
StyleCard 408 552 '冷白玻璃' '#7FB2FF' '#EAF3FF' '#CFE2FF' '#2F6FDB' '#7FB2FF' '#44506A'
StyleCard 90 632 '霓虹玻璃' '#00E5FF' '#241738' '#0B0814' '#00E5FF' '#FFFFFF' '#FFFFFF'
StyleCard 408 632 '极简玻璃' '#D9D5E0' '#F4F3F6' '#D9D6DE' '#6E6878' '#FFFFFF' '#4A4455'

Text $root '界面示意 · 按 v2.0.8 当前代码渲染' 90 842 13 (Solid '#6F6880') | Out-Null

# ── 手机 mockup ─────────────────────────────────────────────
$FX = 1072; $FY = 30; $FW = 430; $FH = 840; $M = 12
$SW = $FW - 2 * $M; $SH = $FH - 2 * $M

$frame = Round $root $FX $FY $FW $FH 46 (Linear @(
        @((Solid '#2B2733'), 0.0), @((Solid '#17151C'), 1.0)
    )) (Solid '#FFFFFF' 0.14) 1
$frame.Effect = [Windows.Media.Effects.DropShadowEffect]::new()
$frame.Effect.Color = [Windows.Media.ColorConverter]::ConvertFromString('#000000')
$frame.Effect.BlurRadius = 52
$frame.Effect.ShadowDepth = 24
$frame.Effect.Direction = 270
$frame.Effect.Opacity = 0.62

$screen = [Windows.Controls.Canvas]::new()
$screen.Width = $SW; $screen.Height = $SH
$screen.Background = Solid '#F7F6F2'
$screen.Clip = [Windows.Media.RectangleGeometry]::new(
    [Windows.Rect]::new(0, 0, $SW, $SH), 36, 36)
[Windows.Controls.Canvas]::SetLeft($screen, $FX + $M)
[Windows.Controls.Canvas]::SetTop($screen, $FY + $M)
$root.Children.Add($screen) | Out-Null

# 状态栏
Text $screen '9:41' 26 8 12 (Solid '#2B2733') 'SemiBold' | Out-Null
Round $screen 330 12 22 8 4 (Solid '#2B2733' 0.75) | Out-Null
Round $screen 358 12 16 8 4 (Solid '#2B2733' 0.55) | Out-Null
Ellipse $screen 381 11 10 10 (Solid '#2B2733' 0.35) | Out-Null

# 搜索行
$search = Round $screen 18 40 310 44 16 (Solid '#FFFFFF' 0.92) (Solid '#E4E0D8') 1
Glyph $screen 0xE721 31 51 17 (Solid '#8A8490') | Out-Null
Text $screen '搜索漫画、作者或 JM 号' 58 54 12.5 (Solid '#9A948C') | Out-Null
$dl = Round $screen 338 40 50 44 14 (Solid '#FFFFFF' 0.92) (Solid '#E4E0D8') 1
Glyph $screen 0xE896 351 51 18 (Solid '#4C4655') | Out-Null

# 分类 chips
$chips = @(
    @('全部', 18, 58, $true),
    @('最新', 82, 48, $false),
    @('同人', 136, 48, $false),
    @('单行本', 190, 60, $false),
    @('韩漫', 256, 48, $false)
)
foreach ($c in $chips) {
    if ($c[3]) {
        Round $screen $c[1] 94 $c[2] 30 15 (Solid '#6152E0') $null 0 | Out-Null
        Text $screen $c[0] ($c[1] + 14) 102 11 (Solid '#FFFFFF') 'SemiBold' | Out-Null
    } else {
        Round $screen $c[1] 94 $c[2] 30 15 (Solid '#FFFFFF' 0.55) (Solid '#DFDAD1') 1 | Out-Null
        Text $screen $c[0] ($c[1] + 12) 102 11 (Solid '#6F6977') | Out-Null
    }
}

# 漫画网格
$cards = @(
    @('夏日回忆', '作者 · 青空', '#6C5CE7', '#FF6FB5', 18, 142),
    @('星海旅人', '作者 · 远野', '#00897B', '#2EE6C8', 209, 142),
    @('雨夜咖啡', '作者 · 木鱼', '#E08A2E', '#FF4D6D', 18, 433),
    @('白昼梦', '作者 · 小满', '#4F46E5', '#9B8CFF', 209, 433)
)
foreach ($c in $cards) {
    $cw = 179; $ch = 239
    $cover = Round $screen $c[4] $c[5] $cw $ch 14 (Linear @(
            @((Solid $c[2]), 0.0), @((Solid $c[3]), 1.0)
        ) 0 0 1 1) | Out-Null
    Ellipse $screen ($c[4] + 34) ($c[5] + 28) 120 120 (Radial @(
            @((Solid '#FFFFFF' 0.28), 0.0), @((Solid '#FFFFFF' 0.0), 1.0))) | Out-Null
    Ellipse $screen ($c[4] + 96) ($c[5] + 150) 62 62 (Solid '#FFFFFF' 0.10) | Out-Null
    Text $screen $c[0] $c[4] ($c[5] + 249) 14 (Solid '#2B2733') 'SemiBold' | Out-Null
    Text $screen $c[1] $c[4] ($c[5] + 270) 11 (Solid '#8B8593') | Out-Null
}

# 悬浮玻璃底栏
$NX = 18; $NY = 742; $NW = 370; $NH = 54
Round $screen $NX $NY $NW $NH 27 (Linear @(
        @((Solid '#FFFFFF' 0.96), 0.0), @((Solid '#FFFFFF' 0.62), 1.0)
    )) (Solid '#FFFFFF' 0.88) 1 | Out-Null
# 彩色浸染
Round $screen ($NX + 1) ($NY + 1) ($NW - 2) ($NH - 2) 26 (Linear @(
        @((Solid '#9B8CFF' 0.22), 0.0), @((Solid '#2EE6C8' 0.15), 0.5), @((Solid '#FFB566' 0.22), 1.0)
    ) 0 0 1 0) | Out-Null
# 顶部镜面线
Round $screen ($NX + 14) ($NY + 1) ($NW - 28) 1.4 1 (Solid '#FFFFFF' 0.90) | Out-Null

# 滑块（首页）
$KX = $NX + 3; $KY = $NY + 4; $KW = 118; $KH = 46
$knob = Round $screen $KX $KY $KW $KH 23 (Linear @(
        @((Solid '#6152E0' 0.62), 0.0), @((Solid '#6152E0' 0.24), 1.0)
    )) (Solid '#6152E0' 0.72) 1
$knob.Effect = [Windows.Media.Effects.DropShadowEffect]::new()
$knob.Effect.Color = [Windows.Media.ColorConverter]::ConvertFromString('#6152E0')
$knob.Effect.BlurRadius = 20
$knob.Effect.ShadowDepth = 0
$knob.Effect.Opacity = 0.45
Round $screen ($KX + 10) ($KY + 1) ($KW - 20) 1.4 1 (Solid '#FFFFFF' 0.62) | Out-Null

$tabs = @(
    @('首页', 0xE80F, 79.5, $true),
    @('书架', 0xE8A4, 202.5, $false),
    @('设置', 0xE713, 325.5, $false)
)
foreach ($t in $tabs) {
    $col = if ($t[3]) { Solid '#6152E0' } else { Solid '#7A7483' }
    Glyph $screen ($t[1]) ($t[2] - 31) ($NY + 17) 18 $col | Out-Null
    Text $screen $t[0] ($t[2] - 6) ($NY + 20) 12 $col $(if ($t[3]) { 'SemiBold' } else { 'Normal' }) | Out-Null
}

# ── 输出 ────────────────────────────────────────────────────
$root.Measure([Windows.Size]::new($W, $H))
$root.Arrange([Windows.Rect]::new(0, 0, $W, $H))
$root.UpdateLayout()

$rtb = [Windows.Media.Imaging.RenderTargetBitmap]::new(
    $W, $H, 96, 96, [Windows.Media.PixelFormats]::Pbgra32)
$rtb.Render($root)
$enc = [Windows.Media.Imaging.PngBitmapEncoder]::new()
$enc.Frames.Add([Windows.Media.Imaging.BitmapFrame]::Create($rtb))
$fs = [IO.File]::Create($out)
try { $enc.Save($fs) } finally { $fs.Close() }

Write-Output "OK $out"
