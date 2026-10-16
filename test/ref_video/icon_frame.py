from PIL import Image
import os

D = r"D:\code\CODE\AI-Android\game\JM\app\src\main\res\drawable-nodpi"
TH = 20

def far(a, b, t=TH):
    return abs(a[0]-b[0]) > t or abs(a[1]-b[1]) > t or abs(a[2]-b[2]) > t

for name in sorted(os.listdir(D)):
    if not name.endswith(".png"):
        continue
    im = Image.open(os.path.join(D, name)).convert("RGB")
    px = im.load()
    W, H = im.size
    border = px[2, 2]

    def inward(pts):
        last = None
        for (x, y) in pts:
            if not far(px[x, y], border):
                last = (x, y)
            else:
                break
        return last

    left  = inward([(i, H // 2) for i in range(0, W // 2)])
    right = inward([(W - 1 - i, H // 2) for i in range(0, W // 2)])
    top   = inward([(W // 2, i) for i in range(0, H // 2)])
    bot   = inward([(W // 2, H - 1 - i) for i in range(0, H // 2)])

    print(f"{name}  {W}x{H}  边色={border}")
    print(f"   粉框厚度 左={None if not left else left[0]+1} 右={None if not right else W-right[0]}"
          f" 上={None if not top else top[1]+1} 下={None if not bot else H-bot[1]}")
    if left and right and top and bot:
        x0, x1 = left[0] + 1, right[0]
        y0, y1 = top[1] + 1, bot[1]
        print(f"   内部区域 ({x0},{y0})-({x1},{y1}) = {x1-x0}x{y1-y0}")
