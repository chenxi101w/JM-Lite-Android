import json, datetime, re

P = r"C:\Users\Administrator\.workbuddy\projects\d-code-CODE-AI-Windows\c351c044-bec2-421f-8816-90331949e15b.jsonl"

def clean(t):
    # 去掉 system-reminder / attached_files 等注入块，只留用户真正打的字
    t = re.sub(r"<system-reminder.*?</system-reminder>", "", t, flags=re.S)
    t = re.sub(r"<identity_context>.*?</identity_context>", "", t, flags=re.S)
    t = re.sub(r"<product_identity>.*?</product_identity>", "", t, flags=re.S)
    t = re.sub(r"<project_context>.*?</project_context>", "", t, flags=re.S)
    t = re.sub(r"<connector-status>.*?</connector-status>", "", t, flags=re.S)
    t = re.sub(r"<expert_selection.*?</expert_selection>", "", t, flags=re.S)
    t = re.sub(r"<user_info>.*?</user_info>", "", t, flags=re.S)
    t = re.sub(r"<attached_files>.*?</attached_files>", "", t, flags=re.S)
    t = re.sub(r"<user_references>.*?</user_references>", "", t, flags=re.S)
    t = re.sub(r"<memory_and_skills_reminder>.*?</memory_and_skills_reminder>", "", t, flags=re.S)
    return " ".join(t.split())

rows = []
with open(P, encoding="utf-8", errors="replace") as f:
    for i, line in enumerate(f):
        line = line.strip()
        if not line:
            continue
        try:
            o = json.loads(line)
        except Exception:
            continue
        if o.get("role") != "user" or o.get("type") != "message":
            continue
        c = o.get("content")
        txt = ""
        if isinstance(c, list):
            for part in c:
                if isinstance(part, dict) and part.get("type") == "input_text":
                    txt += part.get("text", "")
        elif isinstance(c, str):
            txt = c
        c2 = clean(txt)
        ts = o.get("timestamp")
        when = datetime.datetime.fromtimestamp(ts / 1000).strftime("%H:%M:%S") if ts else "?"
        if c2:
            rows.append((i, when, c2))

print(f"共 {len(rows)} 条用户消息（已剔除注入块）")
print("=" * 72)
for i, when, t in rows[-16:]:
    print(f"[行{i:>6}] {when}  {t[:220]}")
