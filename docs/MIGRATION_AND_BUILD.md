# 世界名酒 · 独立构建与旧合并版迁移指南

本文档归档 `KaleidoscopeWorldLiquorPlugin`（`kaleidoscope_world_liquor`）的独立构建契约、版本发布要求与从历史合并版酒馆插件迁移的详细步骤。

---

## 1. 构建环境与组合构建

- 使用 **JDK 25** 与已初始化的 **Minecraft 26.3** 编译依赖构建，统一输出 **Java 21（major 65）** 字节码，面向 **MC 1.21.1–26.3 Paper / Folia** 运行环境。
- Windows 环境请将下方命令中的 `sh ./gradlew` 替换为 `gradlew.bat`。
- 在总仓组合构建（Composite Build）中，直接执行以下命令即可自动链接 `:tavern` 与厨房 `:lib`，无需手动发布至本地 Maven：

```sh
sh ./gradlew :worldliquor:build -PserverDir=/path/to/initialized-26.3-server
```

---

## 2. 独立构建（无总仓环境）

独立构建时，需先将厨房（`kitchen`）、基础酒馆（`tavern`）和本仓（`worldliquor`）检出至**同一版本的 `v<版本>` 标签**，并在三个仓库的共同父目录（子目录名分别为 `kitchen`、`tavern`、`worldliquor`）执行：

```sh
set -e
SERVER=/path/to/initialized-26.3-server
TAG=$(git -C worldliquor describe --tags --exact-match --match 'v*')
for repo in kitchen tavern; do
  test "$(git -C "$repo" rev-parse HEAD)" = "$(git -C "$repo" rev-parse --verify "refs/tags/$TAG^{commit}")"
done
VER=${TAG#v}
(cd kitchen && sh ./gradlew :lib:publishToMavenLocal -PserverDir="$SERVER" -Pversion="$VER" -PlibVersion="$VER")
(cd tavern && ./gradlew publishToMavenLocal -PserverDir="$SERVER" -Pversion="$VER" -PkaleidoscopeLibVersion="$VER")
(cd worldliquor && ./gradlew build -PserverDir="$SERVER" -Pversion="$VER" \
  -PkaleidoscopeLibVersion="$VER" -PkaleidoscopeTavernVersion="$VER")
```

**构建与发布契约说明**：
- 编译与测试从 `mavenLocal()` 读取 `net.kaleidoscope:kaleidoscope-lib` 与 `ict.minesunshineone:kaleidoscope-tavern`，**不会**将基础酒馆打包进 `build/libs/KaleidoscopeWorldLiquorPlugin-<版本>.jar`。
- 正式发布（包括手动触发 `create_release`）要求三个仓库均已存在同名 `v<版本>` 标签；任一缺失时构建直接失败，不会以 `main` 分支替代。
- 历史合并版标签不提供这套独立构建契约。

---

## 3. 部署选项与旧合并版迁移

### 3.1 产物选择

- **全量版**（`KaleidoscopeWorldLiquorPlugin-<版本>.jar`）与 **精简版 + 外置资源包**（`KaleidoscopeWorldLiquorPlugin-<版本>-slim.jar` + `KaleidoscopeWorldLiquorPlugin-<版本>-resourcepack.zip`）二选一，均在同版本 GitHub Releases 附件中提供。
- 精简版不含 `resourcepack/`，下载同版本 `*-resourcepack.zip` 直接解压至 `plugins/CraftEngine/resources/`（压缩包内已自带 `kaleidoscope_world_liquor/resourcepack/` 顶层目录前缀）后执行 `/ce reload all` 即可。
- 两种版本均须与**同版本**厨房（`KaleidoscopeCookeryPlugin`）、基础酒馆（`KaleidoscopeTavernPlugin`）及 CraftEngine `26.11` 共同安装；各上游许可和归属随资源包及 JAR 保留。

### 3.2 从历史合并版迁移

1. **停服与备份**：迁移前务必停服，并完整备份世界存档、插件目录与 CraftEngine 数据。
2. **识别并移除旧合并版**：旧合并版即使文件名带有 `WorldLiquor`，其内部插件名仍为 `KaleidoscopeTavernPlugin`。请先移出旧合并 JAR，并将旧合并资源包 `plugins/CraftEngine/resources/kaleidoscope_tavern/` 归档移至扫描路径之外。
   > **注意**：请勿把已经独立安装的现代基础酒馆目录误当作旧合并包移走。
3. **在备份副本上验证拆分**：
   - 安装同版本的独立基础酒馆与独立世界名酒插件，启动后分别生成独立的 `kaleidoscope_tavern/` 与 `kaleidoscope_world_liquor/` 资源目录；
   - 按命名空间合并你的自定义配置以及 `.new` 差异文件，重新生成并验证 CraftEngine 资源包；
   - **不要**把旧合并包整体复制回去，也不要假设切换插件会自动迁移全部旧存档数据。

### 3.3 `cocktails_121.yml` 酒杯载体自动迁移说明

- `configuration/world_liquor/cocktails_121.yml` 的载体迁移仅更新已识别的完整旧六杯（缺 `highball`）或七杯配置中的旧干/湿状态对。
- 改写前会自动保留 `.pre-glass-carriers-*.bak` 备份文件，且**不会**自动补齐缺失酒杯。
- 若存在其他缺杯、重复杯或自定义载体配置，请人工核对后再启动验证。
