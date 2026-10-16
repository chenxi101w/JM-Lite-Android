from PIL import Image
import os
D = r"D:\code\CODE\AI-Android\game\JM\test\ref_video\frames_v2"
img = Image.open(os.path.join(D, "f_01.png")).convert("RGB")
W, H = img.size
print("size", W, H)
px = img.load()

def lum(p):
    return (p[0]*299 + p[1]*587 + p[2]*114) // 1000

print("\n--- 竖直扫描 x=288（屏幕中线），y 从 1000 到 1280 ---")
prev = None
for y in range(1000, H):
    v = lum(px[288, y])
    if prev is None or abs(v - prev) > 6:
        print(f"  y={y:4d}  lum={v:3d}")
    prev = v

print("\n--- 水平扫描 y=1160（胶囊中部），x 从 0 到 576 ---")
prev = None
for x in range(0, W):
    v = lum(px[x, 1160])
    if prev is None or abs(v - prev) > 6:
        print(f"  x={x:4d}  lum={v:3d}")
    prev = v

print("\n--- 采样点 ---")
for (x, y, tag) in [(288, 1100, "胶囊上方(内容)"), (288, 1160, "胶囊中部"),
                    (10, 1160, "胶囊左外侧"), (566, 1160, "胶囊右外侧"),
                    (288, 1230, "胶囊下方"), (288, 1270, "手势条区")]:
    print(f"  {tag:16s} ({x},{y}) = {px[x, y]}")
