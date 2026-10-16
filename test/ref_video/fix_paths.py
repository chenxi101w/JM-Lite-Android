import os, io, re

ROOTS = [
    r"D:\code\CODE",
    r"C:\Users\Administrator\.workbuddy",
]
SKIP_DIR = re.compile(
    r"(\\\.git\\|\\node_modules\\|\\Private\\|\\blobs\\|\\cache\\|\\plugins\\"
    r"|\\logs\\|\\workspace\\sessions\\|\\binaries\\|\\_archive\\|\\\.venv)",
    re.I)
EXTS = {".md", ".json", ".yaml", ".yml", ".toml", ".txt", ".kt", ".py", ".bat", ".sh"}
PATTERNS = [
    (r"AI-Windows\\AI-Documents", "AI-Documents"),
    (r"AI-Documents", "AI-Documents"),
]

hits = []
for root in ROOTS:
    for dirpath, dirnames, filenames in os.walk(root):
        if SKIP_DIR.search(dirpath + "\\"):
            dirnames[:] = []
            continue
        for fn in filenames:
            if os.path.splitext(fn)[1].lower() not in EXTS:
                continue
            p = os.path.join(dirpath, fn)
            try:
                s = io.open(p, encoding="utf-8").read()
            except Exception:
                continue
            if "AI-Windows" in s and "AI-Documents" in s:
                n = len(re.findall(r"AI-Windows[\\/]AI-Documents", s))
                hits.append((p, n, s))

print(f"命中 {len(hits)} 个文件：")
for p, n, _ in hits:
    print(f"  [{n} 处] {p}")

changed = 0
for p, n, s in hits:
    for pat, rep in PATTERNS:
        s = re.sub(pat, rep, s)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)
    changed += 1
print(f"\n已替换 {changed} 个文件")
