import os, glob
from PIL import Image

def lum(p): return (p[0]*299 + p[1]*587 + p[2]*114)//1000

# 1) v1 静态帧：量图标/文字尺寸与 x 位置
im = Image.open(r"D:\code\CODE\AI-Android\game\JM\test\ref_video\frames_v1\f_01.png").convert("L")
px = im.load()
print("=== v1 静态帧（底栏清晰可见）===")
rows = []
for y in range(1100, 1270):
    n = sum(1 for x in range(16, 560) if px[x, y] < 130)
    rows.append((y, n))
print("逐行暗像素（只打有内容的）：")
run = None
for y, n in rows:
    if n > 0 and run is None: run = y
    if n == 0 and run is not None:
        print(f"   y {run}..{y-1}  高={y-run}")
        run = None
if run: print(f"   y {run}..1269")

# 2) 找胶囊边界：扫描胶囊上边缘（阴影线）
print("\n=== 胶囊竖直边界（x=288 中线，细阈值）===")
prev = px[288, 1100]
for y in range(1100, 1275):
    v = px[288, y]
    if abs(v - prev) >= 3:
        print(f"   y={y}  {prev} -> {v}")
    prev = v

# 3) 用有漫画内容的 v2 帧找胶囊左右边界（白胶囊压在彩图上，边界最明显）
im2 = Image.open(r"D:\code\CODE\AI-Android\game\JM\test\ref_video\seq_v2\s_017.png").convert("L")
px2 = im2.load()
print("\n=== v2 t=1.7s（彩图上的胶囊）水平扫描 y=1190 ===")
prev = px2[0, 1190]
for x in range(1, 576):
    v = px2[x, 1190]
    if abs(v - prev) >= 12:
        print(f"   x={x}  {prev} -> {v}")
    prev = v
