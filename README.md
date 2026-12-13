# 森罗物语 · 世界名酒（私有）

此仓库存放世界名酒独立附属插件（`KaleidoscopeWorldLiquorPlugin`）的专有源码、资源包与数据包内容。

该插件为**独立附属插件**，运行时依赖前置插件：
- `CraftEngine`（26.11）
- `KaleidoscopeCookeryPlugin`（提供共享库 `kaleidoscope-lib`）
- `KaleidoscopeTavernPlugin`（提供酒馆基础功能与扩展 API）

无需再与 `KaleidoscopeTavernPlugin` 互斥安装，直接与森罗厨房、森罗酒馆同时部署即可。

```sh
./gradlew build -PserverDir=/path/to/initialized-server
```

独立仓构建前，请先发布或准备 `net.kaleidoscope:kaleidoscope-lib` 与 `ict.minesunshineone:kaleidoscope-tavern` 至本地 Maven 仓库（或在根组合构建中直接执行 `./gradlew :worldliquor:build -PserverDir=...`）。

使用 Java 25 工具链产出 Java 21（major 65）字节码，面向 MC 1.21.1–26.3 Paper/Folia 与 CraftEngine 26.11，Windows 用 `gradlew.bat`。产物在 `build/libs/`；各上游许可和归属随资源包及 JAR 保留。
