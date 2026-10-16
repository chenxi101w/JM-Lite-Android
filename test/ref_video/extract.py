import subprocess, sys, os
FF = r"C:\Users\Administrator\.workbuddy\binaries\python\envs\default\Lib\site-packages\imageio_ffmpeg\binaries\ffmpeg-win-x86_64-v7.1.exe"
OUT = r"D:\code\CODE\AI-Android\game\JM\test\ref_video"
os.makedirs(OUT, exist_ok=True)
V = {
    "v1": r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\43c52102772c1fda2ea537a7b9f5289d.mp4",
    "v2": r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\bf5336cd69c243601a92ececae6861d7.mp4",
}

def run(args):
    p = subprocess.run(args, capture_output=True, text=True)
    if p.returncode != 0:
        print("FAIL", p.stderr[-800:])
    return p.returncode

# 底部区域（导航栏那一段）：crop y=880 起 400px 高
for name, path in V.items():
    run([FF, "-y", "-hide_banner", "-loglevel", "error", "-i", path,
         "-vf", "fps=5,crop=576:400:0:880,tile=4x4", "-frames:v", "1",
         os.path.join(OUT, f"{name}_bar.png")])
    # 整屏但降采样，用来判断整体运动
    run([FF, "-y", "-hide_banner", "-loglevel", "error", "-i", path,
         "-vf", "fps=5,scale=216:480,tile=4x4", "-frames:v", "1",
         os.path.join(OUT, f"{name}_full.png")])

for f in sorted(os.listdir(OUT)):
    print(f, os.path.getsize(os.path.join(OUT, f)))
