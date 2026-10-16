import subprocess, os, glob
from PIL import Image
FF = r"C:\Users\Administrator\.workbuddy\binaries\python\envs\default\Lib\site-packages\imageio_ffmpeg\binaries\ffmpeg-win-x86_64-v7.1.exe"
OUT = r"D:\code\CODE\AI-Android\game\JM\test\ref_video"
V2 = r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\bf5336cd69c243601a92ececae6861d7.mp4"
V1 = r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\43c52102772c1fda2ea537a7b9f5289d.mp4"

def run(a):
    p = subprocess.run(a, capture_output=True, text=True)
    if p.returncode: print("FAIL", p.stderr[-300:])

def lum(p): return (p[0]*299 + p[1]*587 + p[2]*114)//1000

for tag, path in (("v1", V1), ("v2", V2)):
    d = os.path.join(OUT, f"seq_{tag}")
    os.makedirs(d, exist_ok=True)
    for f in glob.glob(os.path.join(d, "*.png")): os.remove(f)
    run([FF, "-y", "-hide_banner", "-loglevel", "error", "-i", path,
         "-vf", "fps=10", os.path.join(d, "s_%03d.png")])
    files = sorted(glob.glob(os.path.join(d, "*.png")))
    print(f"\n===== {tag}  共 {len(files)} 帧（10fps）=====")
    print(" t(s) | y1130-1210暗像素数 | 暗像素y重心 | 三簇x位置")
    for i, fp in enumerate(files):
        im = Image.open(fp).convert("L")
        px = im.load()
        dark = [(x, y) for y in range(1130, 1211) for x in range(16, 560) if px[x, y] < 120]
        n = len(dark)
        if n:
            cy = sum(y for _, y in dark)/n
            xs = sorted(set(x for x, _ in dark))
            # 聚成簇
            clusters, cur = [], [xs[0]]
            for a, b in zip(xs, xs[1:]):
                if b - a <= 14: cur.append(b)
                else: clusters.append((cur[0], cur[-1])); cur = [b]
            clusters.append((cur[0], cur[-1]))
            cl = [c for c in clusters if c[1]-c[0] >= 6]
            print(f" {i/10:5.1f} | {n:6d} | {cy:7.1f} | {cl}")
        else:
            print(f" {i/10:5.1f} | {n:6d} |       - | -")
