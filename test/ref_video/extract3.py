import subprocess, os
FF = r"C:\Users\Administrator\.workbuddy\binaries\python\envs\default\Lib\site-packages\imageio_ffmpeg\binaries\ffmpeg-win-x86_64-v7.1.exe"
OUT = r"D:\code\CODE\AI-Android\game\JM\test\ref_video"
V = {
 "v1": r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\43c52102772c1fda2ea537a7b9f5289d.mp4",
 "v2": r"D:\tool\Chat\Weixinchat\xwechat_files\wxid_v2vxrrzpf1au22_33e6\msg\video\2026-10\bf5336cd69c243601a92ececae6861d7.mp4",
}
def run(a):
    p = subprocess.run(a, capture_output=True, text=True)
    if p.returncode != 0: print("FAIL", p.stderr[-400:])

# 底部 240px 条带，每秒 2 帧，2列x6行 拼一张（覆盖 6 秒）
for tag, path in V.items():
    run([FF, "-y", "-hide_banner", "-loglevel", "error", "-i", path,
         "-vf", "fps=2,crop=576:240:0:1040,tile=2x6", "-frames:v", "1",
         os.path.join(OUT, f"{tag}_strip.png")])
    print(tag, os.path.getsize(os.path.join(OUT, f"{tag}_strip.png")))
