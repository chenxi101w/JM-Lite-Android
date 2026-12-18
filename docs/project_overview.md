# project_overview.md 项目总览

> 定位 / 技术栈 / 迭代方向 / **项目边界**。最后更新：2026-11-22（对齐 v2.5.4 / versionCode 237）

## 1. 基础信息

| 项 | 值 |
|---|---|
| 项目 | JM 手机轻量版（JM Lite） |
| 包名 | `com.example.jmreader` |
| 类型 | **`android-native`**（`build.gradle.kts` + 无 `app/src/main/python/`） |
| 仓库 | `chenxi101w/JM-Lite-Android`（remote 走 SSH 443，免加速器） |
| 路径 | `E:\1-项目\2-游戏娱乐\JM阅读器\android-lite` |
| 当前版本 | **v2.5.4（versionCode 237）**，真源 = `app/build.gradle.kts` |
| 定位 | 第三方 JM 客户端，手机端轻量版；UI / 交互对齐同类成熟实现 |

## 2. 技术与组件框架

Compose + Material 3 + navigation-compose · OkHttp（自建签名/解密客户端）· Room · 5 套内置色板（v1.29.0 起默认 `clean` 冷白，`ui/theme/Theme.kt`）。
**无 Python / Chaquopy**（v1.4.0 起移除）。详见 `ARCHITECTURE.md`。

## 3. 迭代优化方向

### 3.1 性能 & 体验优化

- **UI 收敛**（**✅ 已完成，v1.29.0 + v1.30.0**）：间距归 4pt 网格 · 圆角 4 档 · 公共 chip（`JmChip`）· 按下态（chip 缩放 + 底栏 Tab 8% 灰）均已落地；仅剩卡片标题显式行高（审查报告第 5 条）
- **主题 surface 去粉调**（**✅ 已完成，v1.29.0**）：新增 `clean` 冷白色板并设为默认，粉调问题清零
- **漫画展示回归**：v1.28.1 重构了 `ComicCard`，被**搜索 / 书架 / 下载 / 收藏四处复用**，需逐处回归

### 3.2 新增体验功能

- **分类页**（用户明确要求，放首页、搜索下面）：接口 `JmApiClient.categoriesFilter()`（`categories/filter`）**已实现，但尚未接 UI**（搜索页分类 chips 目前只是关键词快捷入口）；**独立分类宫格页未做**。分类 slug 只认 `doujin/single/short/hanman/meiman/another/3D`（其它会被服务器静默回退成"全部"）
- 「全部 / 推荐」默认推荐列表 —— 用户明确"以后再说"

## 4. 项目边界【必填】

**做**：手机端（Compose 原生）浏览 / 搜索 / 详情 / 下载 / 本地阅读 · 与成熟实现在 UI 观感上对齐

**不做**：
- **不做**桌面版（桌面全量版 = `jmcomicreader`、轻量版 = `jmcomicreader-lite`，各自独立仓库）
- **不做**服务端 / 账号体系
- **不引入** Python / Chaquopy（保持纯原生）
- **不复制**外部实现的代码：知识库资料只当**事实来源**（接口语义 / 字符串常量 / 资源值），**不做代码复刻**

**合规红线**：知识库资料属**技术学习资料**，不进本项目源码目录。

## 5. 开发备注

- **真机优先**：网络 / IO 改动必须真实跑通；UI 改动要看渲染结果，「编译通过」不算验收
- **需求先落盘** `需求/`：曾有一条长需求因进程崩溃**未写入会话记录**而彻底丢失
- 每版升级日志末尾列「**真机待验证**」，避免"编译过 = 做完"的错觉
- **UI 改版三阶段（强制）**：静态预览 → `tools/ui-tuner` 可交互模拟并导出 JSON → 再改 Compose / 装机。说明见 `方案/20261022_电脑端UI模拟与调参.md`，规则真源见 `ARCHITECTURE.md` §4-11
