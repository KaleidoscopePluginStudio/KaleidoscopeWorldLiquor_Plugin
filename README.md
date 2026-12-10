# 森罗物语 · 世界名酒（私有）

此仓库存放世界名酒专有源码、资源、附魔和与酒馆共用的覆盖配置；公开的基础酒馆仓库不含这些内容。

目前的产物是**世界名酒＋基础酒馆的联装版**，不是可与基础酒馆 JAR 同时加载的第二个运行时插件。它使用固定提交的公共酒馆底座，构建时合并私有覆盖层，不改基础酒馆仓库。服务器应在基础版和此联装版之间选择其一。

```sh
git submodule update --init --recursive
./gradlew build -PserverDir=/path/to/initialized-server
```

Windows 上若提示 "Filename too long"，用 `git -c core.longpaths=true submodule update --init --recursive`，或把仓库放在较短的路径。

使用 Java 25 工具链产出 Java 21（major 65）字节码，面向 MC 1.21.1–26.3 Paper/Folia、CraftEngine 26.11 与前置插件 `KaleidoscopeCookeryPlugin`（提供 `kaleidoscope-lib`），Windows 用 `gradlew.bat`。产物在 `build/libs/`；各上游许可和归属随资源包及 JAR 保留。
