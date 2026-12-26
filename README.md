<p align="center">
  <img src="docs/assets/banner.jpg" alt="森罗物语 · 世界名酒" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/actions/workflows/ci-release.yml"><img src="https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/actions/workflows/ci-release.yml/badge.svg" alt="CI" /></a>
  <a href="https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/releases"><img src="https://img.shields.io/github/v/release/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin?logo=github&label=Release&color=1bd96a" alt="Release" /></a>
  <a href="https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/releases"><img src="https://img.shields.io/github/downloads/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/total?logo=github&label=Downloads&color=6366f1" alt="Downloads" /></a>
  <a href="https://bstats.org/plugin/bukkit/KaleidoscopeWorldLiquorPlugin/36054"><img src="https://img.shields.io/bstats/servers/36054?label=bStats%20Servers&color=3b82f6" alt="bStats Servers" /></a>
  <a href="https://bstats.org/plugin/bukkit/KaleidoscopeWorldLiquorPlugin/36054"><img src="https://img.shields.io/bstats/players/36054?label=bStats%20Players&color=10b981" alt="bStats Players" /></a>
  <img src="https://img.shields.io/badge/Paper%20%2F%20Folia-1.21.1%E2%80%9326.3-orange" alt="Paper & Folia 1.21.1-26.3" />
  <img src="https://img.shields.io/badge/CraftEngine-26.12%2B-4c8bf5" alt="CraftEngine 26.12+" />
  <img src="https://img.shields.io/badge/Upstream-All%20Rights%20Reserved-d32f2f" alt="Upstream All Rights Reserved" />
  <a href="https://qun.qq.com/universal-share/share?ac=1&authKey=rzHoizd0h%2BAuWJN7lwcG3o2ieMDa9maHpgJz%2FdN%2FHTm4il746sC%2FbXaWkqIcxLhv&busi_data=eyJncm91cENvZGUiOiI3MTM3NDc0NDMiLCJ0b2tlbiI6IlpJUnY3aDJqZG5nQW1wb1dTQ0NRQ1ZzeFdWTU9ORTZxS0JmWXNKa0kveDh0a2JKc1Q4TjdnaE1UbjJkTHAyejgiLCJ1aW4iOiI0MzQ5NTAxNzkifQ%3D%3D&data=dQuaM0mZNOJwbKHC59aPMnwt1lSEKDOqkdczg9aPVj1FAbnVqHm-IXs5e0Lc6XUWayEUNTlsURh2ZSFG4_76NA&svctype=4&tempid=h5_group_info"><img src="https://img.shields.io/badge/QQ%20%E4%BA%A4%E6%B5%81%E7%BE%A4-713747443-12B7F5?logo=tencentqq&logoColor=white" alt="QQ 交流群 713747443" /></a>
</p>

<p align="center">
  <a href="https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/releases"><img src="https://img.shields.io/badge/%E4%B8%8B%E8%BD%BD%E5%8F%91%E5%B8%83%E7%89%88-2563eb?style=flat" alt="下载发布版" /></a>
  <a href="docs/CONFIGURATION_GUIDE.md"><img src="https://img.shields.io/badge/%E9%85%8D%E7%BD%AE%E6%89%8B%E5%86%8C-64748b?style=flat" alt="配置手册" /></a>
  <a href="docs/MIGRATION_AND_BUILD.md"><img src="https://img.shields.io/badge/%E6%9E%84%E5%BB%BA%E4%B8%8E%E8%BF%81%E7%A7%BB-64748b?style=flat" alt="构建与迁移" /></a>
  <a href="https://www.minebbs.com/resources/kaleidoscope-world-liquor.19375/"><img src="https://img.shields.io/badge/MineBBS-64748b?style=flat" alt="MineBBS" /></a>
  <a href="https://www.mcmod.cn/class/25477.html"><img src="https://img.shields.io/badge/MC%E7%99%BE%E7%A7%91-64748b?style=flat" alt="MC百科" /></a>
  <a href="https://modrinth.com/mod/kaleidoscope-world-liquor"><img src="https://img.shields.io/badge/Modrinth-64748b?style=flat" alt="Modrinth" /></a>
</p>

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
| [CraftEngine](https://github.com/Xiao-MoMi/craft-engine) | **必需前置** | `26.12+` | 自定义方块、物品与资源包核心框架 |
| [KaleidoscopeCookery_Plugin](https://github.com/KaleidoscopePluginStudio/KaleidoscopeCookery_Plugin) | **必需前置** | **与本插件同版本**（如 `v26.12.19`） | 森罗物语厨房核心插件，提供共享库 `kaleidoscope-lib` |
| [KaleidoscopeTavern_Plugin](https://github.com/KaleidoscopePluginStudio/KaleidoscopeTavern_Plugin) | **必需前置** | **与本插件同版本**（如 `v26.12.19`） | 基础酒馆插件（同装协作，**不再被本插件替换**） |
| [KaleidoscopeClientEnhanced_Mod](https://github.com/KaleidoscopePluginStudio/KaleidoscopeClientEnhanced_Mod) | 可选增强 | MC `1.21–26.3` | 统一 Fabric 客户端增强模组（状态效果 HUD、方块注视卡片、反重力/水上行走预测与酒杯轮廓，无需 Fabric API） |

**安装方式（二选一）**：
1. **完整版（推荐，开箱即用）**：从 [Releases](https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/releases) 下载 `KaleidoscopeWorldLiquorPlugin-<版本>.jar`（内置 CraftEngine 资源包），与上述三项必需前置一同放入 `plugins/` 重启即可。
2. **精简版 + 外置资源包**：从 [Releases](https://github.com/KaleidoscopePluginStudio/KaleidoscopeWorldLiquor_Plugin/releases) 同版本下载 `KaleidoscopeWorldLiquorPlugin-<版本>-slim.jar` 与 `KaleidoscopeWorldLiquorPlugin-<版本>-resourcepack.zip`，将 `-slim.jar` 放入 `plugins/`，并将 `*-resourcepack.zip` 直接解压至 `plugins/CraftEngine/resources/`（压缩包内已自带 `kaleidoscope_world_liquor/resourcepack/` 目录前缀），随后执行 `/ce reload all`。

> 多款森罗插件联装时，建议在 `plugins/CraftEngine/config.yml` 中将 `block.serverside-blocks` 调至 `16000` 及以上并冷启动（已有更高值请勿下调）。
> 从早期合并版酒馆迁移的旧服，请务必先阅读 [**独立构建与迁移指南**](docs/MIGRATION_AND_BUILD.md)。

## 版本与构建

- **运行要求**：Minecraft **`1.21.1–26.3`**（Paper / Folia）、Java **21+**（构建使用 **JDK 25**，统一输出 Java 21 `major 65` 字节码）。
- **对标上游版本**：`Kaleidoscope World Liquor` **`1.2.1-neoforge+1.21.1`**（NeoForge 1.21.1 官方正式版）。
- **26.12.24**：嗨棒改为橙色三份，鲜虾鸡尾酒改为红色两份和粉色一份。旧 `pine_colada` 仅为存档兼容保留，正常使用 `pina_colada`。更新家具染色、收集进度与格瓦斯效果。
- **本地构建**（Windows 请使用 `gradlew.bat`）：
  ```sh
  ./gradlew :worldliquor:build -PserverDir=/path/to/initialized-26.3-server
  ```
  > 产物输出至 `build/libs/`；独立构建脚本与 Maven 本地坐标详见 [`docs/MIGRATION_AND_BUILD.md`](docs/MIGRATION_AND_BUILD.md)。

## 进阶文档

- [服主配置字段表](docs/SETTINGS.md) —— 默认值、取值范围、生效方式、逐件开关与联动设置。
- [配置与开发手册（`docs/CONFIGURATION_GUIDE.md`）](docs/CONFIGURATION_GUIDE.md) —— 目录结构、指令与 `config.yml`、`CabinetItems` `extend:` 机制、冰柜/玻璃酒柜/高脚凳/垂灯行为参数、配方与 21 种专属效果参考
- [独立构建与旧合并版迁移指南（`docs/MIGRATION_AND_BUILD.md`）](docs/MIGRATION_AND_BUILD.md) —— 独立构建契约、同标签发布校验与旧合并版酒馆拆分迁移步骤

## 统计数据

<p align="center">
  <a href="https://bstats.org/plugin/bukkit/KaleidoscopeWorldLiquorPlugin/36054">
    <img src="https://bstats.org/signatures/bukkit/KaleidoscopeWorldLiquorPlugin.svg" alt="bStats 统计曲线" />
  </a>
</p>

## 版权、许可与致谢

- **服务端移植维护**：[KaleidoscopePluginStudio](https://github.com/KaleidoscopePluginStudio)（`MineSunshineOne`）
- **原版模组与版权归属**：[**森罗物语：世界名酒 (Kaleidoscope World Liquor)**](https://modrinth.com/mod/kaleidoscope-world-liquor) · 作者：`BmtUltra, Chenjdy, Bfxm` · [MC百科 #25477](https://www.mcmod.cn/class/25477.html)
- **许可与归属声明**：原版模组为 **`All Rights Reserved`**（原作者 `BmtUltra, Chenjdy, Bfxm`），上游模组名称、设定与素材版权归原作者所有，详细归属与移植说明见 [`pack/licenses/`](pack/licenses/) 及产物 JAR 内 `licenses/`。
