import glob, os
from PIL import Image
D = r"D:\code\CODE\AI-Android\game\JM\test\ref_video\seq_v2"
files = sorted(glob.glob(os.path.join(D, "*.png")))
print("逐行统计「近白像素数」(x 20..556, lum>=242)；胶囊所在行会非常高")
for idx in (16, 17, 19, 20, 44, 45):     # t=1.6/1.7/1.9/2.0/4.4/4.5
    if idx >= len(files): continue
    im = Image.open(files[idx]).convert("L"); px = im.load()
    W, H = im.size
    rows = []
    for y in range(1080, H, 2):
        n = sum(1 for x in range(20, min(556, W)) if px[x, y] >= 242)
        rows.append((y, n))
    peak = max(rows, key=lambda t: t[1])
    if peak[1] < 400:
        print(f"  t={idx/10:.1f}s  底栏不在（峰值仅 {peak[1]}）")
        continue
    band = [y for y, n in rows if n > 400]
    print(f"  t={idx/10:.1f}s  峰值={peak[1]}@y{peak[0]}  连续高白带 y {min(band)}..{max(band)}  高={max(band)-min(band)}px")
    # 胶囊水平范围：取带内中间一行
    ymid = (min(band)+max(band))//2
    xs = [x for x in range(0, W) if px[x, ymid] >= 242]
    if xs:
        # 找最长连续段
        best = cur = [xs[0]]
        for a, b in zip(xs, xs[1:]):
            if b - a <= 2: cur.append(b)
            else:
                if len(cur) > len(best): best = cur
                cur = [b]
        if len(cur) > len(best): best = cur
        print(f"        胶囊水平 x {best[0]}..{best[-1]}  宽={best[-1]-best[0]}px   (屏幕宽 576)")
