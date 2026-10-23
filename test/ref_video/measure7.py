from PIL import Image
p = r"D:\code\02-游戏漫画\Android-JM-Lite\test\ref_video\frames_v1\f_02.png"
im = Image.open(p).convert("L"); px = im.load()

print("胶囊左边缘随 y 变化（顶部圆角轮廓）：")
print("  y   | 左边缘x | 距中心线(1212)的dx")
TOP, BOT = 1168, 1256
for y in range(TOP, TOP + 26, 2):
    # 从左往右找第一个「进入胶囊」的位置：背景~252 -> 内部明显不同
    edge = None
    for x in range(0, 200):
        if abs(px[x, y] - 252) >= 5:
            edge = x
            break
    if edge is not None:
        print(f"  {y} | {edge:6d}  | {edge-21:+d}")

print()
print("胶囊底部圆角轮廓：")
for y in range(BOT, BOT - 26, -2):
    edge = None
    for x in range(0, 200):
        if abs(px[x, y] - 252) >= 5:
            edge = x
            break
    if edge is not None:
        print(f"  {y} | {edge:6d}  | {edge-21:+d}")
