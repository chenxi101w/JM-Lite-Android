from PIL import Image
from collections import deque
import os

SRC = r"D:\code\02-游戏漫画\Android-JM-Lite\app\src\main\res\drawable-nodpi\ic_launcher_preview.png"
DST = r"D:\code\02-游戏漫画\Android-JM-Lite\app\src\main\res\drawable-nodpi\ic_launcher_preview_cutout.png"
PREV = r"D:\code\02-游戏漫画\Android-JM-Lite\test\ref_video\icon_cutout_preview.png"

im = Image.open(SRC).convert("RGBA")
W, H = im.size
px = im.load()

def near_white(c, t=240):
    return c[0] >= t and c[1] >= t and c[2] >= t

# 从四条边做 BFS，把所有与边缘连通的近白像素标记出来（= 图标外部的白底/白角）
seen = [[False] * W for _ in range(H)]
q = deque()
for x in range(W):
    for y in (0, H - 1):
        if near_white(px[x, y][:3]) and not seen[y][x]:
            seen[y][x] = True; q.append((x, y))
for y in range(H):
    for x in (0, W - 1):
        if near_white(px[x, y][:3]) and not seen[y][x]:
            seen[y][x] = True; q.append((x, y))
while q:
    x, y = q.popleft()
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        nx, ny = x + dx, y + dy
        if 0 <= nx < W and 0 <= ny < H and not seen[ny][nx] and near_white(px[nx, ny][:3]):
            seen[ny][nx] = True; q.append((nx, ny))

cnt = sum(1 for y in range(H) for x in range(W) if seen[y][x])
print(f"抠掉的背景像素 {cnt} / {W*H}  = {cnt*100/(W*H):.1f}%")

out = im.copy()
op = out.load()
for y in range(H):
    for x in range(W):
        if seen[y][x]:
            op[x, y] = (0, 0, 0, 0)

# 紧裁到不透明区域
bbox = out.getbbox()
out = out.crop(bbox)
out.save(DST)
print("写出:", DST, out.size, "  紧裁框:", bbox)

# 对比图：左=原图（白底）  右=抠后（放在灰底上，能看出白角没了）
box = 260
left = Image.new("RGBA", (box, box), (255, 255, 255, 255))
right = Image.new("RGBA", (box, box), (238, 238, 242, 255))
src = im.resize((box, box), Image.LANCZOS)
cut = out.resize((box - 24, box - 24), Image.LANCZOS)
left.alpha_composite(src, (0, 0))
right.alpha_composite(cut, (12, 12))
cmp = Image.new("RGB", (box * 2 + 20, box), (255, 255, 255))
cmp.paste(left.convert("RGB"), (0, 0))
cmp.paste(right.convert("RGB"), (box + 20, 0))
cmp.save(PREV)
print("对比图:", PREV)
