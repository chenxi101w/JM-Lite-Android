import os
from PIL import Image

im = Image.open(r"D:\code\02-游戏漫画\Android-JM-Lite\test\ref_video\frames_v1\f_01.png").convert("RGB")
px = im.load(); W, H = im.size

def lum(p): return (p[0]*299 + p[1]*587 + p[2]*114)//1000

def bbox(x0, x1, y0, y1, thr=130):
    pts = [(x, y) for y in range(y0, y1) for x in range(x0, x1) if lum(px[x, y]) < thr]
    if not pts: return None
    xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
    return (min(xs), max(xs), min(ys), max(ys), len(pts))

print("=== 各元素包围盒（视频坐标 576x1280）===")
for name, x0, x1 in [("首页-图标", 60, 110), ("首页-文字", 112, 160),
                     ("分类-图标", 240, 285), ("分类-文字", 288, 335),
                     ("我的-图标", 420, 465), ("我的-文字", 466, 520)]:
    b = bbox(x0, x1, 1170, 1250)
    print(f"  {name}: {b}")

# 红色角标
red = [(x, y) for y in range(1150, 1260) for x in range(16, 560)
       if px[x, y][0] > 150 and px[x, y][0] - px[x, y][2] > 60]
if red:
    xs = [p[0] for p in red]; ys = [p[1] for p in red]
    print(f"  红点角标: x {min(xs)}..{max(xs)}  y {min(ys)}..{max(ys)}  像素={len(red)}")

print("\n=== 胶囊左右边界：扫描 y=1166（上边缘阴影）===")
prev = lum(px[0, 1166]); out = []
for x in range(1, W):
    v = lum(px[x, 1166])
    if abs(v - prev) >= 3: out.append((x, prev, v))
    prev = v
print("  变化点:", out[:6], "...", out[-6:] if len(out) > 6 else "")

print("\n=== 胶囊左右边界：扫描 y=1256（下边缘阴影）===")
prev = lum(px[0, 1256]); out = []
for x in range(1, W):
    v = lum(px[x, 1256])
    if abs(v - prev) >= 3: out.append((x, prev, v))
    prev = v
print("  变化点:", out[:6], "...", out[-6:] if len(out) > 6 else "")
