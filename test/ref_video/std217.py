import io, os, shutil

A = r"D:\code\CODE\AI-Documents"
STD = os.path.join(A, "Standard")
ARC = os.path.join(A, "_archive", "standard-history")

src = os.path.join(STD, "Standard2.16.md")
dst = os.path.join(STD, "Standard2.17.md")
s = io.open(src, encoding="utf-8").read()

# ── ① §4 新增第 3 条 ─────────────────────────────────────────
old4 = """## 4. 本规范体系自身
1. 用**两段**版本号 `MAJOR.MINOR`（体现于文件名），**升版本由 AI 自主决定**：结构重写 → MAJOR+1；新增 / 删除条款、改变判定条件 → MINOR+1，并把改前原文存进 `_archive/standard-history/`。**改措辞、修错字、同步引用路径则原地改、不升版本。**
2. **无论升不升版本，每次改动都要在 `Standard/准则变更记录.md` 加一行**（留档主载体）。累积日志类文件（`准则变更记录.md`、`Template/CHANGELOG.md`）不挂版本号、不参与版本升级。"""
new4 = """## 4. 本规范体系自身
1. 用**两段**版本号 `MAJOR.MINOR`（体现于文件名），**升版本由 AI 自主决定**：结构重写 → MAJOR+1；新增 / 删除条款、改变判定条件 → MINOR+1，并把改前原文存进 `_archive/standard-history/`。**改措辞、修错字、同步引用路径则原地改、不升版本。**
2. **无论升不升版本，每次改动都要在 `Standard/准则变更记录.md` 加一行**（留档主载体）。累积日志类文件（`准则变更记录.md`、`Template/CHANGELOG.md`）不挂版本号、不参与版本升级。
3. **AI 改不到的规则载体要落盘 + 提醒**：各 agent 应用内的自定义指令 / Rules（WorkBuddy 自定义指令、Qoder Rules 等）**不在磁盘上**，AI 无法修改。发现其中内容需要变更（路径过期、与准则冲突、表述含糊、缺关键约束）时，**必须三件事都做**——
   ① 把**现状快照与待改点**落盘到 `Standard/app-level-instructions/`；
   ② **在回复里显式提醒用户去应用设置里修改**（写清改哪一处、建议改成什么）；
   ③ 不得因改不到就沉默、或只在对话里顺带一句。
   判定：只说了「你改不了」而没落盘、或落了盘却没在回复里提醒 = 未遵守。
   > 起因：app 级指令不在磁盘，改不动；且 2026-10-16 文档体系目录迁移后，应用内写死的绝对路径只能靠人工同步——AI 不做记录与提醒，就没人知道要改。"""
assert old4 in s
s = s.replace(old4, new4)
io.open(dst, "w", encoding="utf-8", newline="\n").write(s)
print("① 已生成 Standard2.17.md")

# ── ② 旧版归档 + 移除活跃区旧版 ───────────────────────────────
os.makedirs(ARC, exist_ok=True)
shutil.copy2(src, os.path.join(ARC, "Standard2.16.md"))
os.remove(src)
print("② Standard2.16.md 已归档到 _archive/standard-history/ 并从 Standard/ 移除")

# ── ③ 准则变更记录：顶部加一行（倒序，新在上） ────────────────
rec = os.path.join(STD, "准则变更记录.md")
r = io.open(rec, encoding="utf-8").read()
anchor = "2026-10-16 2.16 "
line = ("2026-10-16 2.17  **新增 §4.3「AI 改不到的规则载体要落盘 + 提醒」**：各 agent 应用内的自定义指令 / Rules"
        "（WorkBuddy 自定义指令、Qoder Rules）不在磁盘上、AI 改不到；发现其中内容需变更（路径过期 / 与准则冲突 / 表述含糊 / 缺关键约束）时，"
        "必须①把现状快照与待改点落盘到 `Standard/app-level-instructions/`；②在回复里显式提醒用户去应用设置修改（写清改哪处、建议改成什么）；"
        "③不得因改不到就沉默或只在对话里顺带一句。判定：只说了「改不了」没落盘、或落了盘没提醒 = 未遵守。"
        "**起因：用户「这种设置里面难改的，你就先找个地方记下来内容，同时提醒我改」——且当天文档体系从 `AI-Windows/AI-Documents` 迁到 "
        "`D:\\code\\CODE\\AI-Documents`，应用内写死的旧绝对路径只能靠人工同步，AI 不做记录+提醒就无人知晓。** 配套新建 "
        "`Standard/app-level-instructions/`（README + WorkBuddy.md 快照；Qoder 待补）\n")
assert anchor in r
r = r.replace(anchor, line + anchor, 1)
io.open(rec, "w", encoding="utf-8", newline="\n").write(r)
print("③ 准则变更记录.md 已加 2.17 一行")

# ── ④ 使用说明.md 同步版本号与文件名 ──────────────────────────
use = os.path.join(A, "使用说明.md")
u = io.open(use, encoding="utf-8").read()
u = u.replace("当前最新版 = **2.16**", "当前最新版 = **2.17**")
u = u.replace("`Standard/Standard2.16.md`", "`Standard/Standard2.17.md`")
u = u.replace(
    "| `Standard/准则变更记录.md` | 每版改了什么、为什么。倒序，一行一版 |",
    "| `Standard/准则变更记录.md` | 每版改了什么、为什么。倒序，一行一版 |\n"
    "| `Standard/app-level-instructions/` | **各 agent 应用内自定义指令 / Rules 的落盘快照**（WorkBuddy / Qoder）。这些指令不在磁盘上、AI 改不到，"
    "故此目录用于**记录现状 + 标注待改点**，并在发现需变更时提醒用户去应用设置修改（准则 §4.3） |", 1)
u = u.replace(
    "| 想查某个技术点 / 技能实现 | `Knowledge/` 下对应条目 |",
    "| 想查某个技术点 / 技能实现 | `Knowledge/` 下对应条目 |\n"
    "| **想确知 app 级自定义指令写了什么 / 有哪些待改** | `Standard/app-level-instructions/` |", 1)
io.open(use, "w", encoding="utf-8", newline="\n").write(u)
print("④ 使用说明.md 已同步（版本号 2.17 + 新增目录登记）")
