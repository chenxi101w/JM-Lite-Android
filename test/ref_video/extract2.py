import subprocess, os
FF = r"C:\Users\Administrator\.workbuddy\binaries\python\envs\default\Lib\site-packages\imageio_ffmpeg\binaries\ffmpeg-win-x86_64-v7.1.exe"
OUT = r"D:\code\CODE\AI-Android\game\JM\test\ref_video"
V2 = r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\bf5336cd69c243601a92ececae6861d7.mp4"
V1 = r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\43c52102772c1fda2ea537a7b9f5289d.mp4"

def run(args):
    p = subprocess.run(args, capture_output=True, text=True)
    if p.returncode != 0:
        print("FAIL", p.stderr[-500:])

# 每秒 2 帧，裁下半屏（bar 所在区域），3x4 拼图
for tag, path in (("v2", V2), ("v1", V1)):
    run([FF, "-y", "-hide_banner", "-loglevel", "error", "-i", path,
         "-vf", "fps=2,crop=576:720:0:560,tile=3x4", "-frames:v", "1",
         os.path.join(OUT, f"{tag}_half.png")])
    # 逐帧单独导出（每秒1帧，全屏），供细看
    sub = os.path.join(OUT, f"frames_{tag}")
    os.makedirs(sub, exist_ok=True)
    run([FF, "-y", "-hide_banner", "-loglevel", "error", "-i", path,
         "-vf", "fps=1", os.path.join(sub, "f_%02d.png")])

for f in sorted(os.listdir(OUT)):
    p = os.path.join(OUT, f)
    print(f, os.path.getsize(p) if os.path.isfile(p) else "<dir>")
