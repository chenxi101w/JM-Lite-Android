from PIL import Image
import os

SRC = r"D:\code\CODE\AI-Android\game\JM\app\src\main\res\drawable-nodpi\ic_launcher_preview.png"
OUT = r"D:\code\CODE\AI-Android\game\JM\app\src\main\res\drawable-nodpi\ic_launcher_preview_art.png"

im = Image.open(SRC).convert("RGB")
px = im.load()
W, H = im.size

def is_pink(c):
    r, g, b = c
    return r > 195 and (r - g) > 22 and (r - b) > 22

def thickness(seq):
    """从外向内数连续粉色的像素数"""
    n = 0
    for (x, y) in seq:
        if is_pink(px[x, y]):
            n += 1
        else:
            break
    return n

L = thickness([(i, H // 2) for i in range(W)])
R = thickness([(W - 1 - i, H // 2) for i in range(W)])
T = thickness([(W // 2, i) for i in range(H)])
B = thickness([(W // 2, H - 1 - i) for i in range(H)])
print(f"图 {W}x{H}")
print(f"粉框厚度  左={L} 右={R} 上={T} 下={B}")

box = (L, T, W - R, H - B)
print(f"裁切框 {box}  -> {box[2]-box[0]}x{box[3]-box[1]}")

art = im.crop(box)
# 放大到 512 便于肉眼检查
art_big = art.resize((512, 512), Image.LANCZOS)
art.save(OUT)
print("已写出:", OUT, art.size)

# 顺带做一张「原图 vs 裁后」对比图，给用户看
cmp = Image.new("RGB", (art.size[0] * 2 + 24, art.size[1] + 40), (255, 255, 255))
cmp.paste(im, (0, 40))
cmp.paste(art, (art.size[0] + 24, 40))
cmp = cmp.resize((cmp.size[0] * 2, cmp.size[1] * 2), Image.LANCZOS)
CMP = r"D:\code\CODE\AI-Android\game\JM\test\ref_video\icon_before_after.png"
cmp.save(CMP)
print("对比图:", CMP, cmp.size)

# 再出一张放大版裁后图（检查质量）
PREV = r"D:\code\CODE\AI-Android\game\JM\test\ref_video\icon_art_big.png"
art_big.save(PREV)
print("放大检查图:", PREV)
