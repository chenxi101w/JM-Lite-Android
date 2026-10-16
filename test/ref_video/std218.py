import io, os, shutil

A = r"D:\code\CODE\AI-Documents"
STD = os.path.join(A, "Standard")
ARC = os.path.join(A, "_archive", "standard-history")

# ── ① 准则 2.17 → 2.18：§4 加第 4 条 ──────────────────────────
src = os.path.join(STD, "Standard2.17.md")
dst = os.path.join(STD, "Standard2.18.md")
s = io.open(src, encoding="utf-8").read()

anchor = "## 5. UI / 交互 / 视觉 与 主动调研"
assert anchor in s
new_item = """4. **跨 agent 交接（换 agent 前先蒸馏）**：用户准备切换到其他 agent 时——
   ① **交棒侧必须蒸馏**：把当前项目记忆写进 `Memory/<项目名>.md`，其中**必须含「交接状态」小节**：
      **当前版本** · **最近改动** · **未验证项（并写明怎么验）** · **下一步建议**。已稳定的工作日志条目一并蒸馏。
   ② **交棒侧必须给交接清单**：在回复里列出新 agent 该读的文件（**绝对路径 + 阅读顺序**）。
   ③ **接棒侧必须先读，未读不得开工**，顺序为：`Standard/Standard<版本>.md`（准则）
      → `Memory/<项目名>.md`（+ 跨项目 `Memory/_cross-project.md`）→ 项目 `docs/` 三件套。
   ④ **项目根放指针文件**（`AGENTS.md` 或该 agent 的等价约定文件）指向上述两份，
      使新 agent **不依赖其应用设置**也能找到知识库。
   判定：只说了「蒸馏好了」却没给交接清单、或 `Memory/<项目>.md` 缺「交接状态」小节 = 未遵守。
   > 起因：记忆散在各工作区 `.workbuddy/memory/`，**其他 agent 读不到**，换 agent 等于从零开始。

"""
s = s.replace(anchor, new_item + anchor, 1)
io.open(dst, "w", encoding="utf-8", newline="\n").write(s)
shutil.copy2(src, os.path.join(ARC, "Standard2.17.md"))
os.remove(src)
print("① Standard2.18.md 已生成；2.17 已归档")

# ── ② 变更记录加一行 ──────────────────────────────────────────
rec = os.path.join(STD, "准则变更记录.md")
r = io.open(rec, encoding="utf-8").read()
a2 = "2026-10-16 2.17 "
line = ("2026-10-16 2.18  **新增 §4.4「跨 agent 交接（换 agent 前先蒸馏）」**：切 agent 前三件事——"
        "① 交棒侧把项目记忆蒸馏进 `Memory/<项目名>.md` 且**必须含「交接状态」小节**（当前版本 / 最近改动 / **未验证项及验证方法** / 下一步建议）；"
        "② 交棒侧在回复里给**交接清单**（新 agent 该读的文件绝对路径 + 顺序）；"
        "③ 接棒侧**必须先读**准则 → `Memory/<项目>.md`(+`_cross-project.md`) → 项目 `docs/` 三件套，**未读不得开工**；"
        "④ 项目根放**指针文件**（AGENTS.md 等）指向上述两份，使新 agent 不依赖应用设置也能找到。"
        "判定：只报「蒸馏好了」没给清单、或 Memory 文件缺「交接状态」= 未遵守。"
        "**起因：用户「换 agent 前我找你蒸馏一下，然后去另一个 agent 无缝衔接」——根因是记忆散在各工作区 `.workbuddy/memory/`，其他 agent 读不到。**\n")
assert a2 in r
r = r.replace(a2, line + a2, 1)
io.open(rec, "w", encoding="utf-8", newline="\n").write(r)
print("② 变更记录已加 2.18")

# ── ③ 使用说明同步版本号 ──────────────────────────────────────
use = os.path.join(A, "使用说明.md")
u = io.open(use, encoding="utf-8").read()
u = u.replace("当前最新版 = **2.17**", "当前最新版 = **2.18**")
u = u.replace("`Standard/Standard2.17.md`", "`Standard/Standard2.18.md`")
u = u.replace(
    "| **接手某个已有项目 / 想知道它踩过哪些坑** | `Memory/<项目名>.md`；**跨项目通用经验**看 `Memory/_cross-project.md` |",
    "| **接手某个已有项目 / 想知道它踩过哪些坑** | `Memory/<项目名>.md`；**跨项目通用经验**看 `Memory/_cross-project.md`。"
    "**换 agent 交接看 §4.4**：先读准则 → `Memory/<项目>.md` → 项目 `docs/` 三件套，未读不得开工 |", 1)
io.open(use, "w", encoding="utf-8", newline="\n").write(u)
print("③ 使用说明已同步 2.18")

# ── ④ Memory/README.md 登记「交接状态」要求 ───────────────────
mr = os.path.join(A, "Memory", "README.md")
m = io.open(mr, encoding="utf-8").read()
old = "| **已知未做 / 遗留** | 明确搁置的事项 + 搁置原因 | 避免后来者重复踩 |"
new = old + "\n| **交接状态**（换 agent 必备） | 当前版本 · 最近改动 · **未验证项（写明怎么验）** · 下一步建议 | 准则 §4.4；缺这节等于不能无缝接棒 |"
assert old in m
m = m.replace(old, new, 1)
io.open(mr, "w", encoding="utf-8", newline="\n").write(m)
print("④ Memory/README.md 已登记「交接状态」")
