# AGENTS.md · 本项目 AI 协作入口（**唯一入口**）

> **任何 AI agent 接手本项目，从这里开始。** 本文件**只给路径与顺序，不摘录规则内容**
> —— 规则真源在下面的文件里，摘录会造成多真源、改一处忘一处。
>
> 体量已标出（KB），**按需权衡**：第一层每次必读，第二层用到才读，别预先全读。

---

## 🟥 第一层 · 每次必读（约 29 KB）

| # | 文件 | KB | 作用 |
|---|---|---|---|
| 1 | `D:\code\CODE\AI-Documents\Standard\Standard2.18.md` | 12 | **准则正文（最高优先级）**。与任何其它指令冲突时以它为准 |
| 2 | `D:\code\CODE\AI-Documents\Standard\types\android-native.md` | 3 | **项目类型准则**（本项目 = `android-native`） |
| 3 | `docs\交接.md` | 4 | ⭐ **现在在哪 / 未验证项 / 下一步** —— 接手先读这个 |
| 4 | `docs\记忆.md` | 6 | 项目经验（不变量 / 接口语义 / 实测参数），**每条带验证戳** |
| 5 | `docs\TASKS.md` | 4 | **现在在干什么**（正在搞 / 待办 / 放一边 / 待优化） |
| 6 | `docs\ARCHITECTURE.md` | 8 | 目录职责 / 依赖 / 流程 + **§4 项目专属约束（规则唯一真源）** |

## 🟨 第二层 · 按需（用到才读，**别预先读**）

| 文件 | 什么时候读 |
|---|---|
| `AI-Documents\Standard\ENVIRONMENT.md` | **涉及路径 / 版本 / 环境变量**时（准则 §2.5） |
| `AI-Documents\Knowledge\跨项目经验.md` | **首次**接触本工作区时读一次（跨项目通用经验） |
| `AI-Documents\使用说明.md` · `项目登记表.md` | 要**找项目**或**改文档体系**时 |
| `docs\ARCHITECTURE.md` | 需要架构 / 依赖 / **项目边界**时 |
| `docs\CHANGELOG.md` | 需要版本历史时 |
| `docs\project_overview.md` | 需要项目定位 / 迭代方向时 |

## ⬜ 第三层 · 只查不改

| 文件 | 用途 |
|---|---|
| `AI-Documents\Standard\准则变更记录.md` | 想知道**某条规则为什么加的** |
| `AI-Documents\Standard\app-level-instructions\` | 看 app 级自定义指令现状与**待改点**（⚠️ 其正文**不作规则读**） |

---

## 项目内文件

| 路径 | 内容 | 真源？ |
|---|---|---|
| `docs\TASKS.md` | 任务状态清单 | ✅ **任务状态的唯一真源** |
| `docs\ARCHITECTURE.md` | 目录职责 / 依赖 / 业务流程 / **项目专属约束** | ⚠️ **尚未建**（准则 §0.1 要求） |
| `docs\project_overview.md` · `CHANGELOG.md` | 定位与边界 / 版本日志 | ⚠️ 尚未建（现有 `项目总览.md` 是草稿） |
| `docs\升级日志\vX.Y.Z.md` | 每版改动 + 原因 + **真机待验证项** | ✅ 已用 |
| `docs\需求\` · `docs\方案\` | 需求原文落盘 / 方案与审查 | ✅ 已用 |

### ⚠️ 项目专属约束 / 不变量 —— **真源在哪**

| 状态 | 位置 |
|---|---|
| **真源（已建）** | `docs\ARCHITECTURE.md` §4 —— 约束只写这里 |
| ~~历史~~ | `docs\记忆.md` §1 已改为**指针**（不再复制内容） |

> ✅ 2026-10-16 已完成迁移。
> **改约束只改 `docs\ARCHITECTURE.md`**，别在本文件或 `记忆.md` 里再抄一份。

---

## 构建与推送

```bash
export JAVA_HOME="D:\code\APP\Studio\jbr"
./gradlew assembleDebug --offline     # 产物自动拷到 D:\code\CODE\AI-Android\apk\
```
`git push origin main`（remote 走 SSH 443，免加速器）。

---
*本文件按准则 §4.4④ 建立，2026-10-16 按「阅读路径复盘」重构为三层清单。*
*改准则版本号时，记得同步第一层的路径。*
