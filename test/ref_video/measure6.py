import os
from PIL import Image
p = r"D:\code\CODE\AI-Android\game\JM\test\ref_video\frames_v1\f_02.png"
im = Image.open(p).convert("L"); px = im.load()
W, H = im.size
print("文件:", os.path.basename(p), W, "x", H)
print("\nx=288（正中，避开图标）逐行亮度 y=1140..1279:")
row = []
for y in range(1140, H):
    row.append(f"{y}:{px[288,y]}")
print("  " + "  ".join(row))
print("\nx=180（首页与分类之间）:")
row = []
for y in range(1140, H):
    row.append(f"{y}:{px[180,y]}")
print("  " + "  ".join(row))
print("\ny=1210 逐列亮度 x=0..80 (找左边距):")
print("  " + "  ".join(f"{x}:{px[x,1210]}" for x in range(0, 80, 2)))
print("\ny=1210 逐列亮度 x=496..575 (找右边距):")
print("  " + "  ".join(f"{x}:{px[x,1210]}" for x in range(496, 576, 2)))
