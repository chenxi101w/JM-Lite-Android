from PIL import Image
p = r"D:\code\CODE\AI-Android\game\JM\app\src\main\res\drawable-nodpi\ic_launcher_preview.png"
im = Image.open(p).convert("RGB"); px = im.load(); W, H = im.size
print(f"{W}x{H}")
print("\n水平中线 y=96，x=0..46 的颜色：")
print("  " + "  ".join(f"{x}:{px[x,96]}" for x in range(0, 47, 2)))
print("\n竖直中线 x=96，y=0..46 的颜色：")
print("  " + "  ".join(f"{y}:{px[96,y]}" for y in range(0, 47, 2)))
print("\n四个角：", px[0,0], px[W-1,0], px[0,H-1], px[W-1,H-1])
print("中心：", px[96,96])
print("\n沿对角线 (0,0)->(40,40)：")
print("  " + "  ".join(f"{i}:{px[i,i]}" for i in range(0, 41, 2)))
