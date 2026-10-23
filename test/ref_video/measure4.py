import subprocess, os, glob
from PIL import Image
FF = r"C:\Users\Administrator\.workbuddy\binaries\python\envs\default\Lib\site-packages\imageio_ffmpeg\binaries\ffmpeg-win-x86_64-v7.1.exe"
OUT = r"D:\code\02-游戏漫画\Android-JM-Lite\test\ref_video\tr"
V2 = r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\bf5336cd69c243601a92ececae6861d7.mp4"
os.makedirs(OUT, exist_ok=True)
for f in glob.glob(os.path.join(OUT, "*.png")): os.remove(f)

# 取 2.4s ~ 3.2s，30fps
subprocess.run([FF, "-y", "-hide_banner", "-loglevel", "error", "-ss", "2.4", "-t", "0.9",
                "-i", V2, "-vf", "fps=30", os.path.join(OUT, "t_%03d.png")],
               capture_output=True, text=True)
files = sorted(glob.glob(os.path.join(OUT, "*.png")))
print(f"帧数 {len(files)}  (t=2.40 起，30fps)")
print(" t(s)  | 高亮像素数(>=254) | 其y重心 | y范围")
for i, fp in enumerate(files):
    im = Image.open(fp).convert("L"); px = im.load()
    pts = [(x, y) for y in range(1120, 1275) for x in range(100, 500) if px[x, y] >= 253]
    n = len(pts)
    if n > 200:
        ys = [y for _, y in pts]
        print(f" {2.4+i/30:5.2f} | {n:6d} | {sum(ys)/n:7.1f} | {min(ys)}..{max(ys)}")
    else:
        print(f" {2.4+i/30:5.2f} | {n:6d} |       - | 底栏不在")
