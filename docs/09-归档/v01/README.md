# JM 阅读器 · android-lite 端文档

> 本目录是 **JM 阅读器 android-lite 端**的现行文档真源；代码在 `E:/1-项目/2-游戏娱乐/JM阅读器/android-lite/`。
> 版本真源 = `android-lite/app/build.gradle.kts`：当前 **versionCode=237 / versionName=2.5.4**。
> 2026-11-22 结构优化：删除了旧「文档已迁出」试点说明（该试点早已回退）。

## 目录导航

| 文件 / 目录 | 用途 |
|---|---|
| `project_overview.md` | 项目概览（含版本记录） |
| `ARCHITECTURE.md` | 架构说明 |
| `TASKS.md` | 本项目任务（自动生成，真源在 `E:/0-计划`） |
| `交接.md` | 端级交接：**开工必读** |
| `优化记录.md` | 优化流水账（现行索引） |
| `升级日志.md` | 全量升级日志（旧档：v1.28.1 → v2.0.8，续档见下） |
| `升级日志/` | 按版本拆分的详版日志（v2.5.0 起） |
| `方案/` | 现行方案文档（历史方案已移入 `_archive/`） |
| `lessons/` | 踩坑库（带证据） |
| `_archive/` | 历史归档：结论已被后续版本实现或超越，**只供回溯，勿当待办** |

## 版本日志说明

升级日志分三处，按下列顺序查：

1. `升级日志.md` —— v1.28.1 → v2.0.8 的旧档（12 条）
2. `升级日志/` —— v2.5.0 → v2.5.4 的详版（5 篇，统一入口见 `升级日志/README.md`）
3. `android-lite/CHANGELOG.md` —— v1.0.0 → v2.2.4 的代码侧日志（66 条）；与上面两处有重叠，以本目录为准

> v2.5.4 详版已补（`升级日志/v2.5.4.md`）；v2.0.9 ~ v2.4.9 仅 CHANGELOG 有索引，见 `升级日志/v2.0.9-v2.4.9-缺档说明.md`。统一入口 = `升级日志/README.md`。

## docs 与代码目录的职责边界（2026-11-22 定）

> 项目里 `docs-android-lite/`（文档）与 `android-lite/`（代码）都有 README / CHANGELOG 等同名文件，容易改错。以本表为准。

| 内容 | 真源位置 | 代码目录 `android-lite/` 里的是什么 |
|---|---|---|
| 交接状态 / 未验证项 | `docs-android-lite/交接.md` | 无（`AGENTS.md` 只给指针） |
| 项目约束（§4） | `docs-android-lite/ARCHITECTURE.md` | 无 |
| 任务状态 | `E:/0-计划`（全局）+ `docs-android-lite/TASKS.md`（快照） | 无 |
| 升级日志详版 | `docs-android-lite/升级日志/` | 无 |
| 版本变更索引 | `docs-android-lite/升级日志/README.md` | `CHANGELOG.md` = **索引式汇总**（详细看这里 → docs） |
| 踩坑 / 方案 / 归档 | `docs-android-lite/lessons/` · `方案/` · `_archive/` | 无 |
| AI 入口 | `docs-android-lite/交接.md`（开工必读） | `AGENTS.md` = AI 协作唯一入口（只给路径，不抄规则） |

**规则**：改文档去 `docs-android-lite/`；改代码去 `android-lite/app/src/`。`AGENTS.md` 里的 `docs\...` 是旧目录名（现 `docs-android-lite\...`），路径已漂移，**接手时按本表换算**。

> ⚠️ 另发现：`android-lite/README.md` 内容损坏（5985 B / 328 行全是 `\amd*.dll` 驱动文件名，非项目说明），与 `AGENTS.md` 描述不符。属「全零/损坏文件修复」线，**本次未改**，已留此记录待专项处理。

<!-- AUTO:CHILDREN 由 scan-readmes.mjs 生成，勿手改 -->
| 子项 | 类型/大小 | 条目 |
|---|---|---|
| `_archive/` | 目录 | 9 |
| `方案/` | 目录 | 3 |
| `升级日志/` | 目录 | 7 |
| `lessons/` | 目录 | 4 |
| `交接.md` | 13 KB |
| `升级日志.md` | 52 KB |
| `优化记录.md` | 11 KB |
| `ARCHITECTURE.md` | 6 KB |
| `project_overview.md` | 3 KB |
| `TASKS.md` | 5 KB |
<!-- AUTO:END -->
