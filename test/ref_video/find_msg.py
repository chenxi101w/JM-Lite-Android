import json, os, sys

P = r"C:\Users\Administrator\.workbuddy\projects\d-code-CODE-AI-Windows\c351c044-bec2-421f-8816-90331949e15b.jsonl"
print("文件大小:", os.path.getsize(P), "字节")

def texts_of(obj):
    """从各种结构里把可读文本抽出来"""
    out = []
    m = obj.get("message")
    if isinstance(m, dict):
        c = m.get("content")
        if isinstance(c, str):
            out.append(c)
        elif isinstance(c, list):
            for part in c:
                if isinstance(part, dict) and part.get("type") == "text":
                    out.append(part.get("text", ""))
                elif isinstance(part, str):
                    out.append(part)
    if isinstance(obj.get("content"), str):
        out.append(obj["content"])
    return out

rows = []
with open(P, "r", encoding="utf-8", errors="replace") as f:
    for i, line in enumerate(f):
        line = line.strip()
        if not line:
            continue
        try:
            o = json.loads(line)
        except Exception:
            continue
        role = o.get("role") or (o.get("message", {}) if isinstance(o.get("message"), dict) else {}).get("role") \
            or o.get("type") or ""
        ts = o.get("timestamp") or o.get("createdAt") or o.get("time") or ""
        if str(role).lower() in ("user", "human"):
            for t in texts_of(o):
                t = t.strip()
                if t and not t.startswith("<") and "system-reminder" not in t:
                    rows.append((i, ts, t))

print(f"\n共解析到 {rows} 条 user 文本" if isinstance(rows, tuple) else f"\n共解析到 {len(rows)} 条 user 文本")
print("=" * 70)
for i, ts, t in rows[-14:]:
    t1 = " ".join(t.split())
    print(f"[行{i}] {ts}\n  {t1[:300]}\n")
