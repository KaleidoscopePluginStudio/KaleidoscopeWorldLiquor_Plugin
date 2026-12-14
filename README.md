<div align="center">

<img src="docs/assets/banner.jpg" width="840" alt="森罗物语 · 世界名酒" />

# 🍸 森罗物语 · 世界名酒（Kaleidoscope World Liquor）

**基于 [CraftEngine](https://github.com/Xiao-MoMi/craft-engine) 的 Minecraft Java 服务端独立附属插件**

[![CI & Release](https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/actions/workflows/ci-release.yml/badge.svg)](https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/actions/workflows/ci-release.yml)
[![Version](https://img.shields.io/badge/Version-26.12.14-blue?style=flat-square)](https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/releases)
![Visibility](https://img.shields.io/badge/Repo-Private-555555?style=flat-square)
![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1--26.3-4CAF50?style=flat-square)
![Platform](https://img.shields.io/badge/Paper%20%7C%20Folia-Java%2021-EF6C00?style=flat-square)
![CraftEngine](https://img.shields.io/badge/CraftEngine-26.11-4C8BF5?style=flat-square)
![License](https://img.shields.io/badge/Upstream-All%20Rights%20Reserved-D32F2F?style=flat-square)
[![QQ 交流群](https://img.shields.io/badge/QQ%E4%BA%A4%E6%B5%81%E7%BE%A4-713747443-12B7F5?style=flat-square&logo=tencentqq&logoColor=white)](https://qun.qq.com/universal-share/share?ac=1&authKey=rzHoizd0h%2BAuWJN7lwcG3o2ieMDa9maHpgJz%2FdN%2FHTm4il746sC%2FbXaWkqIcxLhv&busi_data=eyJncm91cENvZGUiOiI3MTM3NDc0NDMiLCJ0b2tlbiI6IlpJUnY3aDJqZG5nQW1wb1dTQ0NRQ1ZzeFdWTU9ORTZxS0JmWXNKa0kveDh0a2JKc1Q4TjdnaE1UbjJkTHAyejgiLCJ1aW4iOiI0MzQ5NTAxNzkifQ%3D%3D&data=dQuaM0mZNOJwbKHC59aPMnwt1lSEKDOqkdczg9aPVj1FAbnVqHm-IXs5e0Lc6XUWayEUNTlsURh2ZSFG4_76NA&svctype=4&tempid=h5_group_info)
[![bStats Servers](https://img.shields.io/bstats/servers/36054?style=flat-square&label=Servers&color=1565C0)](https://bstats.org/plugin/bukkit/KaleidoscopeWorldLiquorPlugin/36054)
[![bStats Players](https://img.shields.io/bstats/players/36054?style=flat-square&label=Players&color=2E7D32)](https://bstats.org/plugin/bukkit/KaleidoscopeWorldLiquorPlugin/36054)

[📦 下载发布版](https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/releases) · [📘 配置与开发手册](docs/CONFIGURATION_GUIDE.md) · [🔧 独立构建与迁移指南](docs/MIGRATION_AND_BUILD.md) · [📊 bStats 统计](https://bstats.org/plugin/bukkit/KaleidoscopeWorldLiquorPlugin/36054) · [💬 QQ 交流群 (713747443)](https://qun.qq.com/universal-share/share?ac=1&authKey=rzHoizd0h%2BAuWJN7lwcG3o2ieMDa9maHpgJz%2FdN%2FHTm4il746sC%2FbXaWkqIcxLhv&busi_data=eyJncm91cENvZGUiOiI3MTM3NDc0NDMiLCJ0b2tlbiI6IlpJUnY3aDJqZG5nQW1wb1dTQ0NRQ1ZzeFdWTU9ORTZxS0JmWXNKa0kveDh0a2JKc1Q4TjdnaE1UbjJkTHAyejgiLCJ1aW4iOiI0MzQ5NTAxNzkifQ%3D%3D&data=dQuaM0mZNOJwbKHC59aPMnwt1lSEKDOqkdczg9aPVj1FAbnVqHm-IXs5e0Lc6XUWayEUNTlsURh2ZSFG4_76NA&svctype=4&tempid=h5_group_info) · [📖 MC百科原版资料](https://www.mcmod.cn/class/25477.html) · [🌐 Modrinth 原版模组](https://modrinth.com/mod/kaleidoscope-world-liquor)

</div>

---

## 简介

本插件（`KaleidoscopeWorldLiquorPlugin` / `kaleidoscope_world_liquor`）将原版模组《森罗物语：世界名酒》的特色佳酿、鸡尾酒调配、冰柜与酒馆家具完整迁移至 Paper / Folia + CraftEngine 服务端。插件采用**独立附属架构**，与基础酒馆（`KaleidoscopeTavern_Plugin`）和厨房核心（`KaleidoscopeCookery_Plugin`）共同安装协作，**不再替换或覆盖基础酒馆**。原版客户端通过服务端资源包即可游玩，可选搭配统一客户端增强模组获得 HUD 与特效预测体验。

## 核心特性

- **世界名酒与鸡尾酒体系**：完整收录各国经典烈酒、酿造饮品与调酒配方，同步上游 `1.2.0` 新增的嗨棒（Highball）、4 种扩展调酒色系、七杯鸡尾酒载体与交替摇酒器路由。
- **冰柜与多色酒馆家具**：新增制冷冰柜（支持接酒桶水龙头自动灌液）、5 款窖藏酒柜、5 款吧台酒柜、5 款玻璃酒柜、16 色高脚方凳与 2 款垂灯装饰，打造沉浸式酒廊。
- **特色效果、画作与唱片**：内置 21 种定制饮酒状态效果（反重力、敌意/寻宝感知、斩首、幸运重抽等）、主题酒馆画作（含画框重塑）、酿造加速附魔书与自定义音乐唱片。
- **解耦式酒馆扩展架构**：直接基于基础酒馆公开扩展 API 与厨房共享库运行，零侵入基础酒馆资源命名空间。

## 依赖与安装

| 依赖项 | 类型 | 版本要求 | 说明 |
| --- | --- | --- | --- |
| [CraftEngine](https://github.com/Xiao-MoMi/craft-engine) | **必需前置** | `26.11` | 自定义方块、物品与资源包核心框架 |
| [KaleidoscopeCookery_Plugin](https://github.com/KaleidoscopePluginStudio/KaleidoscopeCookery_Plugin) | **必需前置** | **与本插件同版本**（如 `v26.12.14`） | 森罗物语厨房核心插件，提供共享库 `kaleidoscope-lib` |
| [KaleidoscopeTavern_Plugin](https://github.com/KaleidoscopePluginStudio/KaleidoscopeTavern_Plugin) | **必需前置** | **与本插件同版本**（如 `v26.12.14`） | 基础酒馆插件（同装协作，**不再被本插件替换**） |
| [KaleidoscopeClientEnhanced_Mod](https://github.com/KaleidoscopePluginStudio/KaleidoscopeClientEnhanced_Mod) | 可选增强 | MC `1.21–26.3` | 统一 Fabric 客户端增强模组（状态效果 HUD、方块注视卡片、反重力/水上行走预测与酒杯轮廓，无需 Fabric API） |

**安装方式（二选一）**：
1. **完整版（推荐，开箱即用）**：从 [Releases](https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/releases) 下载 `KaleidoscopeWorldLiquorPlugin-<版本>.jar`（内置 CraftEngine 资源包），与上述三项必需前置一同放入 `plugins/` 重启即可。
2. **精简版 + 外置资源包**：从 [Releases](https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/releases) 同版本下载 `KaleidoscopeWorldLiquorPlugin-<版本>-slim.jar` 与 `KaleidoscopeWorldLiquorPlugin-<版本>-resourcepack.zip`，将 `-slim.jar` 放入 `plugins/`，并将 `*-resourcepack.zip` 直接解压至 `plugins/CraftEngine/resources/`（压缩包内已自带 `kaleidoscope_world_liquor/resourcepack/` 目录前缀），随后执行 `/ce reload all`。

> 多款森罗插件联装时，建议在 `plugins/CraftEngine/config.yml` 中将 `block.serverside-blocks` 调至 `16000` 及以上并冷启动（已有更高值请勿下调）。
> 从早期合并版酒馆迁移的旧服，请务必先阅读 [**独立构建与迁移指南**](docs/MIGRATION_AND_BUILD.md)。

## 版本与构建

- **运行要求**：Minecraft **`1.21.1–26.3`**（Paper / Folia）、Java **21+**（构建使用 **JDK 25**，统一输出 Java 21 `major 65` 字节码）。
- **对标上游版本**：`Kaleidoscope World Liquor` **`1.2.0-neoforge+1.21.1-fix`**（NeoForge 1.21.1 官方正式版）。
- **本地构建**（Windows 请使用 `gradlew.bat`）：
  ```sh
  ./gradlew :worldliquor:build -PserverDir=/path/to/initialized-26.3-server
  ```
  > 产物输出至 `build/libs/`；独立构建脚本与 Maven 本地坐标详见 [`docs/MIGRATION_AND_BUILD.md`](docs/MIGRATION_AND_BUILD.md)。

## 进阶文档

- [配置与开发手册（`docs/CONFIGURATION_GUIDE.md`）](docs/CONFIGURATION_GUIDE.md) —— 目录结构、指令与 `config.yml`、`CabinetItems` `extend:` 机制、冰柜/玻璃酒柜/高脚凳/垂灯行为参数、配方与 21 种专属效果参考
- [独立构建与旧合并版迁移指南（`docs/MIGRATION_AND_BUILD.md`）](docs/MIGRATION_AND_BUILD.md) —— 独立构建契约、同标签发布校验与旧合并版酒馆拆分迁移步骤

---

## 版权、许可与致谢

- **服务端移植维护**：[KaleidoscopePluginStudio](https://github.com/KaleidoscopePluginStudio)（`MineSunshineOne`）
- **原版模组与版权归属**：[**森罗物语：世界名酒 (Kaleidoscope World Liquor)**](https://modrinth.com/mod/kaleidoscope-world-liquor) · 作者：`BmtUltra, Chenjdy, Bfxm` · [MC百科 #25477](https://www.mcmod.cn/class/25477.html)
- **许可与隐私声明**：原版模组为 **`All Rights Reserved`**（闭源），原始归属与声明见 [`pack/licenses/WORLD_LIQUOR_NOTICE.txt`](pack/licenses/WORLD_LIQUOR_NOTICE.txt) 及产物 JAR 内 `licenses/`。本私有仓库仅用于内部学习、服务端适配与受控测试，**严禁公开再分发上游闭源资源**。
