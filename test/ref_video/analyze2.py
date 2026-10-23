import os, glob
from PIL import Image
D = r"D:\code\02-游戏漫画\Android-JM-Lite\test\ref_video\seq_v2"
files = sorted(glob.glob(os.path.join(D, "*.png")))
prev = None
print(" t(s) | 暗像素数 | y重心 | x簇")
for i, fp in enumerate(files):
    im = Image.open(fp).convert("L"); px = im.load()
    dark = [(x, y) for y in range(1100, 1240) for x in range(16, 560) if px[x, y] < 120]
    n = len(dark)
    if n:
        cy = sum(y for _, y in dark)/n
        xs = sorted(set(x for x, _ in dark))
        cl, cur = [], [xs[0]]
        for a, b in zip(xs, xs[1:]):
            if b - a <= 14: cur.append(b)
            else: cl.append((cur[0], cur[-1])); cur = [b]
        cl.append((cur[0], cur[-1]))
        cl = [c for c in cl if c[1]-c[0] >= 5]
        sig = (round(n/40), round(cy/3))
        if sig != prev:
            print(f" {i/10:5.1f} | {n:6d} | {cy:7.1f} | {cl}")
            prev = sig
    else:
        if prev != "none":
            print(f" {i/10:5.1f} | {n:6d} |       - |  (无暗像素=底栏不在)")
            prev = "none"
