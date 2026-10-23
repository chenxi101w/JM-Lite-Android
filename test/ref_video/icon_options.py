from PIL import Image, ImageDraw
from collections import deque

SRC = r"D:\code\02-游戏漫画\Android-JM-Lite\app\src\main\res\drawable-nodpi\ic_launcher_preview.png"
PRE = r"D:\code\02-游戏漫画\Android-JM-Lite\test\ref_video\icon_options.png"

im = Image.open(SRC).convert("RGBA")
W, H = im.size
px = im.load()

def near_white(c, t=240):
    return c[0] >= t and c[1] >= t and c[2] >= t

# ── 方案 B：只抠掉外部白角（保留粉框）──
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
B = im.copy(); bp = B.load()
for y in range(H):
    for x in range(W):
        if seen[y][x]:
            bp[x, y] = (0, 0, 0, 0)

# ── 方案 A：连粉框一起去掉，只留画面 ──
# 几何解：外框圆角 R≈39px、框厚 t≈10px（内圆角 29、内边界距边 10）
#   对角线上内边界 = (R-t)(1-1/√2) + t/√2 ≈ 18.5 —— 与实测「白 0-12 / 粉 13-17 / 内容 18+」吻合
# 遮罩取内缩 14、圆角 25：对角线边界 7.3+9.9=17.2 < 18 → 粉框全清；
#   且能顺带把框内那圈白线（实测在 x=182 = 内边界处）一起去掉。
SS = 4
mask = Image.new("L", (W * SS, H * SS), 0)
d = ImageDraw.Draw(mask)
INSET, RAD = 14, 25
d.rounded_rectangle(
    [INSET * SS, INSET * SS, (W - INSET) * SS - 1, (H - INSET) * SS - 1],
    radius=RAD * SS, fill=255,
)
mask = mask.resize((W, H), Image.LANCZOS)
A = im.copy()
A.putalpha(mask)

def panel(img, title, bg=(240, 240, 244, 255), box=280):
    c = Image.new("RGB", (box, box + 28), (255, 255, 255))
    inner = Image.new("RGBA", (box, box), bg)
    art = img.resize((box - 30, box - 30), Image.LANCZOS)
    inner.alpha_composite(art, (15, 15))
    c.paste(inner.convert("RGB"), (0, 28))
    ImageDraw.Draw(c).text((8, 8), title, fill=(30, 30, 30))
    return c

p0 = panel(im, "0 现状（白角 + 粉框 + 灰卡片）")
pA = panel(A, "A 去粉框，只留画面")
pB = panel(B, "B 保留粉框，去掉白角")
out = Image.new("RGB", (280 * 3 + 40, 308), (255, 255, 255))
for i, p in enumerate((p0, pA, pB)):
    out.paste(p, (i * (280 + 20), 0))
out.save(PRE)
print("选项图:", PRE, out.size)
A.save(r"D:\code\02-游戏漫画\Android-JM-Lite\test\ref_video\icon_optA.png")
B.save(r"D:\code\02-游戏漫画\Android-JM-Lite\test\ref_video\icon_optB.png")
print("A/B 单图已存")
