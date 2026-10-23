# AGENTS.md · 本项目 AI 协作入口（**唯一入口**）

> **任何 AI agent 接手本项目，从这里开始。** 本文件**只给路径与顺序，不摘录规则内容**
> —— 规则真源在下面的文件里，摘录会造成多真源、改一处忘一处。
>
> 体量为**实测值**（KB），**按需权衡**：第一层每次必读，第二层用到才读，别预先全读。

---

## 🟥 第一层 · 每次必读（约 28 KB）

| # | 文件 | KB | 作用 |
|---|---|---|---|
| 1 | `D:\code\AI-Documents\准则\准则3.0.md` | 6.6 | **准则必读主干（最高优先级）**。与任何其它指令冲突时以它为准 |
| 2 | `D:\code\AI-Documents\准则\types\android-native.md` | 3.7 | **项目类型准则**（本项目 = `android-native`） |
| 3 | `docs\交接.md` | 3.5 | ⭐ **现在在哪 / 未验证项 / 下一步** —— 接手先读这个 |
| 4 | `D:\code\AI-Documents\记忆\Android-JM-Lite.md` | 5.6 | 项目经验（不变量 / 接口语义 / 实测参数），**每条带验证戳** |
| 5 | `docs\TASKS.md` | 3.6 | **现在在干什么**（正在搞 / 待办 / 放一边 / 待优化） |
| 6 | `docs\ARCHITECTURE.md` | 5.1 | 目录职责 / 依赖 / 流程 + **§4 项目专属约束（规则唯一真源）** |

## 🟨 第二层 · 按需（用到才读，**别预先读**）

| 文件 | 什么时候读 |
|---|---|
| `D:\code\AI-Documents\准则\准则选读.md` | **交付 / 发版 / 改体系 / 判类型存疑**时（§5~§8） |
| `D:\code\AI-Documents\速查\环境.md` | **涉及路径 / 版本 / 环境变量**时（必读主干 §2.5） |
| `D:\code\AI-Documents\知识\跨项目经验.md` | **首次**接触本工作区时读一次（跨项目通用经验） |
| `D:\code\AI-Documents\README.md` · `速查\项目登记表.md` | 要**找项目**或**改文档体系**时 |
| `docs\project_overview.md` | 需要项目定位 / 迭代方向 / **项目边界**时 |
| `docs\方案\20261022_电脑端UI模拟与调参.md` · `tools\ui-tuner\` | **要做/改 UI、出预览、调尺寸和收放时必读必用**（三阶段门禁） |
| `docs\CHANGELOG.md` | 需要版本历史时 |

## ⬜ 第三层 · 只查不改

| 文件 | 用途 |
|---|---|
| `D:\code\AI-Documents\准则\准则变更记录.md` | 想知道**某条规则为什么加的** |

---

## 项目内文件

| 路径 | 内容 | 真源？ |
|---|---|---|
| `docs\TASKS.md` | 任务状态清单 | ✅ **任务状态的唯一真源** |
| `docs\ARCHITECTURE.md` | 目录职责 / 依赖 / 业务流程 / **项目专属约束** | ✅ **项目专属约束的唯一真源** |
| `docs\project_overview.md` · `CHANGELOG.md` | 定位与边界 / 版本日志 | ✅ 已建 |
| `docs\升级日志\vX.Y.Z.md` | 每版改动 + 原因 + **真机待验证项** | ✅ 已用 |
| `docs\需求\` · `docs\方案\` | 需求原文落盘 / 方案与审查 | ✅ 已用 |
| `tools\ui-tuner\` | 电脑端 UI 调参器（静态模拟收放 + 导出 JSON；UI 改版必走） | ✅ **规则在 ARCHITECTURE §4-11** |

### ⚠️ 项目专属约束 / 不变量 —— **真源在哪**

| 状态 | 位置 |
|---|---|
| **真源（已建）** | `docs\ARCHITECTURE.md` §4 —— 约束只写这里 |
| ~~历史~~ | `D:\code\AI-Documents\记忆\Android-JM-Lite.md` §1 已改为**指针**（不再复制内容） |

> ✅ 2026-10-16 已完成迁移。
> **改约束只改 `docs\ARCHITECTURE.md`**，别在本文件或 `AI-Documents\记忆\Android-JM-Lite.md` 里再抄一份。

---

## 构建与推送

```bash
export JAVA_HOME="D:\App\Code\Android\jbr"
./gradlew assembleDebug               # 产物：app/build/outputs/apk/debug/app-debug.apk
# ⚠️ 不要加 --offline（会卡在 foojay 插件）；中文路径已由 android.overridePathCheck=true 放行
```
`git push origin main`（remote 走 SSH 443，免加速器）。

---

*本文件按准则 §7.4④ 建立，2026-10-16 按「阅读路径复盘」重构为三层清单。*
*2026-10-16 准则拆为必读（`准则3.0.md`）+ 选读（`准则选读.md`）后，第一层已同步。*
