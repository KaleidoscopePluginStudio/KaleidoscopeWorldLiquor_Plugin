# 森罗物语 · 世界名酒（私有）

此仓库存放世界名酒独立附属插件（`KaleidoscopeWorldLiquorPlugin`）的专有源码、资源包与数据包内容。

该插件为**独立附属插件**，运行时依赖前置插件：
- `CraftEngine`（26.11）
- `KaleidoscopeCookeryPlugin`（提供共享库 `kaleidoscope-lib`）
- `KaleidoscopeTavernPlugin`（提供酒馆基础功能与扩展 API）

## 构建与发布

使用 JDK 25 和已准备好的 Minecraft 26.3 编译依赖，输出 Java 21（major 65）字节码，面向 MC 1.21.1–26.3 Paper/Folia。Windows 使用 `gradlew.bat`。总仓组合构建执行 `sh ./gradlew :worldliquor:build -PserverDir=/path/to/initialized-26.3-server`，直接依赖 `:tavern` 和厨房 `:lib`，不需要手工发布到 Maven。

独立构建时，先将厨房、基础酒馆和本仓检出到同一版本的 `v<版本>` 标签，以下在三个仓库的共同父目录执行（目录名分别为 `kitchen`、`tavern`、`worldliquor`）：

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

编译和测试从 `mavenLocal()` 读取 `net.kaleidoscope:kaleidoscope-lib` 与 `ict.minesunshineone:kaleidoscope-tavern`，不会把基础酒馆打进 `build/libs/KaleidoscopeWorldLiquorPlugin-<版本>.jar`。正式发布（包括手动 `create_release`）要求三个仓库都已有同名标签；缺失时失败，不使用 `main` 替代。旧合并版标签不提供这套独立构建契约。

## 部署与旧服升级

- 全量版和 `-slim.jar` 二选一。精简版不带 `resourcepack/`，需另行提供同版本资源。两种版本均须与同版本厨房、基础酒馆及 CraftEngine 26.11 同装。各上游许可和归属随资源包及 JAR 保留。
- 从旧合并版迁移时，先停服并备份世界、插件和 CraftEngine 数据。旧合并版即使文件名带 `WorldLiquor`，插件名也是 `KaleidoscopeTavernPlugin`。移出旧合并 JAR，将旧合并包 `plugins/CraftEngine/resources/kaleidoscope_tavern/` 归档到扫描路径外。不要把已有的独立基础酒馆目录当作合并包移走。
- 在备份副本上验证，分别生成 `kaleidoscope_tavern/` 和 `kaleidoscope_world_liquor/`，按命名空间合并自定义配置及 `.new` 差异，重新生成并验证资源包。不要把合并包整体复制回去，也不要假设切换插件会自动迁移存档。
- `configuration/world_liquor/cocktails_121.yml` 的载体迁移只更新已识别的完整旧六杯（缺 `highball`）或七杯配置中的旧干湿状态对。改写前保留 `.pre-glass-carriers-*.bak`；不自动补杯。其他缺杯、重复杯或自定义载体需人工核对。
