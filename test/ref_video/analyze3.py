import subprocess, os, glob
from PIL import Image
FF = r"C:\Users\Administrator\.workbuddy\binaries\python\envs\default\Lib\site-packages\imageio_ffmpeg\binaries\ffmpeg-win-x86_64-v7.1.exe"
OUT = r"D:\code\CODE\AI-Android\game\JM\test\ref_video"
V = {
 "n1": r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\2993c51b9f9b02935d32bfd37db6c4b3.mp4",
 "n2": r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\e0ff2e4564c3fbfd23de7b4ce9f303a6.mp4",
}

def probe(p):
    r = subprocess.run([FF, "-hide_banner", "-i", p], capture_output=True, text=True)
    for l in r.stderr.splitlines():
        if "Duration" in l or "Stream #0:0" in l:
            print("   ", l.strip())

def run(a):
    r = subprocess.run(a, capture_output=True, text=True)
    if r.returncode: print("FAIL", r.stderr[-300:])

def lum(p): return (p[0]*299 + p[1]*587 + p[2]*114)//1000

for tag, path in V.items():
    print(f"===== {tag}  {os.path.basename(path)} =====")
    probe(path)
    d = os.path.join(OUT, f"seq_{tag}")
    os.makedirs(d, exist_ok=True)
    for f in glob.glob(os.path.join(d, "*.png")): os.remove(f)
    run([FF, "-y", "-hide_banner", "-loglevel", "error", "-i", path,
         "-vf", "fps=10", os.path.join(d, "s_%03d.png")])
    files = sorted(glob.glob(os.path.join(d, "*.png")))
    print(f"  帧数(10fps)={len(files)}")
    # 底栏三项特征：在 1100..1240 找暗像素簇
    print("  t(s) | 暗像素数 | x簇(底栏应为3簇: ~80-150/~250-330/~430-500)")
    for i, fp in enumerate(files):
        if i % 3: continue
        im = Image.open(fp).convert("L"); px = im.load()
        W, H = im.size
        pts = [(x, y) for y in range(1100, min(1245, H)) for x in range(16, W-16) if px[x, y] < 120]
        n = len(pts)
        if not n:
            print(f"  {i/10:5.1f} | {n:6d} | -")
            continue
        xs = sorted(set(x for x, _ in pts))
        cl, cur = [], [xs[0]]
        for a, b in zip(xs, xs[1:]):
            if b - a <= 14: cur.append(b)
            else: cl.append((cur[0], cur[-1])); cur = [b]
        cl.append((cur[0], cur[-1]))
        cl = [c for c in cl if c[1]-c[0] >= 5]
        print(f"  {i/10:5.1f} | {n:6d} | {cl}")
