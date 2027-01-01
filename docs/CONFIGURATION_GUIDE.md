# 📘 森罗物语 · 世界名酒 配置与开发手册

> **服主入口**：[配置字段表、默认值、范围与重载方式](SETTINGS.md)。下文保留 CE 行为与配方的详细写法。

> 返回主说明文档：[README.md](../README.md) · 相关技术文档：[独立构建与旧合并版迁移指南](MIGRATION_AND_BUILD.md)

## 基本标识与前置

| 项目 | 说明 |
| --- | --- |
| **包名** | `ict.minesunshineone.worldliquor` |
| **主类** | `ict.minesunshineone.worldliquor.plugin.KaleidoscopeWorldLiquorPlugin` |
| **引导类（Bootstrap）** | `ict.minesunshineone.worldliquor.plugin.WorldLiquorBootstrap` |
| **主命名空间** | `kaleidoscope_world_liquor:`（另含可选回退命名空间 `smc:`、`kaleidoscope_twilight:`，以及扩展挂画 `kaleidoscope_tavern:*_painting`） |
| **展示模型命名空间** | `show:kaleidoscope_world_liquor/` 与 `show:kaleidoscope_tavern/` |
| **行为与自定义段命名空间** | 复用基础酒馆 `kaleidoscope_tavern:` 契约（如 `kaleidoscope_tavern:freezer`、`kaleidoscope_tavern:freezer_recipes`、`kaleidoscope_tavern:cabinet_items`） |
| **API / 平台要求** | Minecraft `1.21.1–26.3`（Paper / Folia），Java `21+`，`kaleidoscope-lib API >= 13` |

### 🔗 三重必需前置与独立共装架构

本插件采用**独立附属架构**，与基础酒馆同装协作，**不再替换或覆盖 `KaleidoscopeTavernPlugin`**，启动时必须同时满足以下三项前置：

| 前置插件 | 版本要求 | 职责 |
| --- | --- | --- |
| **CraftEngine** | `26.11` | 自定义方块、物品、配方解析与资源包分发 |
| **KaleidoscopeCookeryPlugin** | **与本插件同版本** | 提供共享核心库 `kaleidoscope-lib`（`AddonPlugin`、托管包安装器、`EffectService`、`BlockHudService`、`RecipeHub`、`ConsumptionGuards`） |
| **KaleidoscopeTavernPlugin** | **与本插件同版本** | 提供酒桶酿造、摇酒器、酒柜/地窖柜/高脚凳/垂灯行为、`TapSink` 接水龙头接口与饮品效果/提示词注册表 |

插件在 `onEnable()` 中全部通过基础酒馆的公开扩展 API 挂载能力（零侵入基础酒馆资源文件）：
- `registerStoolVariant(new FixedChairExtension())` —— 注册 16 色世界名酒高脚方凳变体；
- `registerTapSink(...)` —— 让酒桶水龙头可直接向下方冰柜灌液；
- `registerBarrelUseHandler(...)` —— 接入「酿造加速」原生附魔书右键酒桶加速；
- `registerDrinkWaterPolicy(...)` / `registerDrinkShatterHandler(...)` / `registerBottlePopSound(...)` —— 对齐 7 款鸡尾酒玻璃杯的含水回收、碎裂与开瓶音效；
- `registerExtraRecipeStation(...)` —— 将冰柜配方页挂载至 `/ktrecipe` 与 `/kwlrecipe` 统一图鉴；
- `DrinkTooltipText.registerColorName(...)` —— 注册棕、橙、淡蓝、粉 4 种扩展调酒色系名称。

### 📦 拆包安装与多包联装提示

1. **全量版（推荐）**：直接从 Releases 下载 `KaleidoscopeWorldLiquorPlugin-<版本>.jar`（内嵌 `pack.zip` 含完整 `resourcepack/`），与三项必需前置一同放入 `plugins/` 重启即可。
2. **精简版 + 外置资源包**：从 Releases 同版本附件下载 `KaleidoscopeWorldLiquorPlugin-<版本>-slim.jar` 与 `KaleidoscopeWorldLiquorPlugin-<版本>-resourcepack.zip`：
   - 将 `-slim.jar` 放入 `plugins/`，启动后会通过托管安装器自动释放配置到 `plugins/CraftEngine/resources/kaleidoscope_world_liquor/`；
   - 将 `*-resourcepack.zip` 直接解压至 `plugins/CraftEngine/resources/`（压缩包内已包含 `kaleidoscope_world_liquor/resourcepack/` 顶层目录前缀，切勿再解压进子目录以免双重嵌套），再执行 `/ce reload all` 重新生成下发资源包。
3. **升级与冲突保护**：托管安装器会通过 `.kaleidoscope-managed.properties` 追踪默认文件哈希；若服主手工改过某份 `.yml`，插件升级时**不会覆盖你的改动**，而是在同目录生成 `.new` 文件供手工合并。
4. **方块状态上限**：多款森罗插件联装时，请在 `plugins/CraftEngine/config.yml` 中将 `block.serverside-blocks` 调至 **`16000` 及以上**并冷启动（已有更高值请勿下调）。

---

## ⚙️ `config.yml`、指令与权限

### 插件配置（`plugins/KaleidoscopeWorldLiquorPlugin/config.yml`）

`features` 是运行时玩法开关，旧配置缺项保持开启，不会改写已有配置文件。修改后执行 `/ce reload all` 或仅重载本插件 `/kwl reload`。

```yaml
features:
  brew-accelerator-book: true  # 允许用酿造加速附魔书加速酒桶；不影响管理员命令、自然酿造和铁砧限制。
  food-effects: true  # 世界名酒和联动回退酒的饮用、溅射效果；与基础酒馆独立，不改原版物品组件。
  treasure-sense: true  # 宝藏感知和相关高亮。
  hostile-detection: true  # 敌对生物探测和高亮。
  reverse-gravity: true  # 反重力及对应移动预测。
  water-walking: true  # 水上行走及对应碰撞预测。
  luck-bonus-loot: true  # 幸运效果的额外战利品抽取，不更改普通掉落。
  furniture-seating: true  # 世界名酒固定椅入座，与基础酒馆独立。

# 世界名酒专属配置
world_liquor:
  # 是否启用「那个，我也想喝喝看」（kaleidoscope_world_liquor:creative_flight，饮用嗨棒获得 30 秒）的创造模式飞行能力。
  # 默认关闭（false），以保障生存服平衡与防作弊安全；服主如需开启请手动改为 true 并重载配置或重启服务器。
  # 关闭时，饮用嗨棒仍会正常生效并显示效果提示，但绝不会授予玩家飞行权限。
  creative_flight_enabled: false
```

- 该开关对生存/冒险模式玩家生效，**绝不接管或撤销**创造/旁观模式或其它权限插件原本赋予的飞行；切换世界、死亡、下线或插件卸载时会自动安全回收临时飞行权限。
- 修改后执行 `/kwl reload` 立即生效，无需重启。

### 指令与权限

| 指令 | 别名 | 说明 | 所需权限 |
| --- | --- | --- | --- |
| `/kwl status` | `/kworldliquor status` | 查看已加载 CE 物品数、冰柜配方数、幸运重抽与酿造加速附魔状态、以及 `captain_gift`/`reverse_gravity` 桥状态 | 无（仅查看） |
| `/kwl recipes [设备] [页码]` | `/kworldliquor recipes` | 玩家打开世界名酒图鉴 GUI；控制台分页输出配方文本（如 `freezer`） | `kaleidoscope_world_liquor.recipe.browse`（默认 `op`） |
| `/kwlrecipe [设备]` | — | 快捷打开世界名酒配方图鉴（可直达 `freezer`） | `kaleidoscope_world_liquor.recipe.browse`（默认 `op`） |
| `/kwl give <玩家> <物品ID> [数量]` | `/kworldliquor give` | 发放指定命名空间物品（省略命名空间默认 `kaleidoscope_world_liquor:`，数量 `1~64`） | `kaleidoscope_world_liquor.admin`（默认 `op`） |
| `/kwl reload` | `/kworldliquor reload` | 重载 `config.yml` 并刷新饮品提示词；CE 配方与效果请使用 `/ce reload all` | `kaleidoscope_world_liquor.admin`（默认 `op`） |
| `/kwl brew <add\|max>` | `/ktbrew <add\|max>`、`/brew <add\|max>` | 对准星 5 格内正在酿造的酒桶执行品质 `+1`（`add`）或直接拉满（`max`），遵守领地保护且不消耗附魔书与冷却 | `kaleidoscope_world_liquor.admin`（默认 `op`） |

---

## 📁 配置目录结构

玩法配置释放于 `plugins/CraftEngine/resources/kaleidoscope_world_liquor/`，由包根 `pack.yml` 固定声明命名空间：

```yaml
namespace: kaleidoscope_world_liquor
version: 26.12.20
author: MineSunshineOne; original attribution in licenses/
```

```
kaleidoscope_world_liquor/
├── pack.yml                                  固定 namespace，插件据此定位资源包
├── configuration/
│   └── world_liquor/
│       ├── bar_cabinets.yml                  5 种木材吧台酒柜 + bar_cabinet 摆放规则与展示模型工厂
│       ├── cellar_cabinets.yml               5 种木材窖藏酒柜 + cellar_cabinet 摆放规则与展示模型工厂
│       ├── glass_bar_cabinets.yml            5 种木材玻璃酒柜（shape 9 态连接）与展示模型工厂
│       ├── cabinet_additions.yml             通过 extend: 向基础酒馆窖藏柜增量追加黑名单
│       ├── freezer.yml                       冰柜方块/配方 + 液面展示模型 + 5 条冰柜配方 + 4 款联动冰品
│       ├── stools.yml                        16 色世界名酒高脚方凳（legacy_chair_water 属性）与合成配方
│       ├── pendant_lamps.yml                 绿/粉 2 款垂灯（共享 tavern 顶槽）与染色合成配方
│       ├── drinks.yml                        19 种瓶装世界名酒 + 可乐/汤力水 + 19 条酒桶配方 + 品质效果表
│       ├── cocktails_121.yml                 7 款玻璃杯特调鸡尾酒（含嗨棒）方块、独占载体与效果表
│       ├── cocktail_ingredients.yml          4 新色系调酒标签注册 + 名酒容器/最低品质元数据 + 3 款基酒色系覆写
│       ├── shaker_recipes.yml                18 条摇酒器特调与交替配方（支持 #tag|item 备选语法）
│       ├── beheading.yml                     斩首（beheading）效果排除的 Boss 实体列表
│       ├── loot.yml                          世界名酒幸运（luck）全局战利品重抽概率
│       ├── sensing.yml                       寻宝感知（treasure_sense）纯原版客户端高亮线框展示模型
│       ├── effect_icons.yml                  17 个状态效果字形图集（font: kaleidoscope_world_liquor:effects）
│       ├── paintings.yml                     8 幅扩展挂画（furniture_item）与展示模型
│       ├── painting_reframes.yml             挂画无序重塑互转配方
│       ├── record.yml                        酒吧唱片（custom_record）物品与合成配方
│       ├── category.yml                      CraftEngine 物品浏览器分类目录
│       └── twilight_lang.yml                 4 款联动冰品中英文翻译
├── licenses/
│   └── WORLD_LIQUOR_NOTICE.txt               上游原作者版权与归属声明
└── resourcepack/                             模型、贴图、音频与中英文语言文件（拆包部署时由 *-resourcepack.zip 提供）
```

> **内置原生数据包（`source-data.zip`）**：JAR 内同步打包原版数据包，由 `WorldLiquorBootstrap` 自动挂载，包含：
> - `data/kaleidoscope_tavern/tags/item/cocktail_ingredient_{brown,orange,light_blue,pink}.json` 与合并入口 `cocktail_ingredient.json`；
> - `data/kaleidoscope_world_liquor/enchantment/brew_accelerator.json`（酿造加速附魔，已加入原版附魔台、随机战利品与村民交易标签，且 `supported_items` 为空标签仅以附魔书形式存在）；
> - `data/kaleidoscope_world_liquor/jukebox_song/random_disc.json`（酒吧唱片机曲目，比较器输出 `6`）。

修改任意 `.yml` 后，在游戏内或控制台执行 `/ce reload all` 即可生效。

---

## 📛 命名规范、工厂与标签

### 命名空间约定

| 命名空间 / 前缀 | 用途 | 示例 |
| --- | --- | --- |
| `kaleidoscope_world_liquor:` | 世界名酒专属物品、方块、配方、状态效果、附魔、唱片曲目 | `kaleidoscope_world_liquor:maotai` |
| `kaleidoscope_tavern:` | 复用的基础酒馆行为类型、自定义配置段、共享酒品标签、扩展挂画 | `kaleidoscope_tavern:freezer`、`kaleidoscope_tavern:dream_painting` |
| `show:kaleidoscope_world_liquor/...` / `show:kaleidoscope_tavern/...` | 纯展示模型物品（用于实体渲染器、酒柜瓶身、冰柜液面与寻宝线框） | `show:kaleidoscope_world_liquor/visual/brew/oak_glass_bar_cabinet/single` |
| `smc:` / `kaleidoscope_twilight:` | 遵循上游模组 ID 的可选联动回退物品与效果（见下方回退机制） | `smc:ice_tea`、`kaleidoscope_twilight:pochi_pudding` |
| `#<命名空间>:<标签名>` | 物品或方块标签引用 | `#kaleidoscope_tavern:cocktail_ingredient_light_blue` |

### 🧩 工厂 `config_factory#`

吧台柜、窖藏柜与玻璃酒柜的展示模型均通过 CraftEngine 的 `config_factory#` 批量生成（例如 `bar_cabinets.yml` 中的 `config_factory#bar_cabinets_visuals`、`cellar_cabinets.yml` 中的 `config_factory#cellar_cabinets_visuals`、`glass_bar_cabinets.yml` 中的 `config_factory#glass_bar_cabinets_visuals`）：

```yaml
config_factory#bar_cabinets_visuals:
  instances:
    - path: brew/oak_bar_cabinet/single
    - path: brew/oak_bar_cabinet/left
    - path: brew/oak_bar_cabinet/middle
    - path: brew/oak_bar_cabinet/right
  blueprint:
    items:
      show:kaleidoscope_world_liquor/visual/${path}:
        material: minecraft:paper
        model: kaleidoscope_world_liquor:block/${path}
        data:
          item_name: <!i><gray>展示模型
```

### 🏷️ 物品/方块标签与 `CabinetItems` `extend:` 增量挂载机制

世界名酒用到的核心标签如下：

| 标签 | 类别 | 作用 |
| --- | --- | --- |
| `kaleidoscope_tavern:alcohol` | 物品标签 | 标记可参与酒吧唱片合成等通用酒类判定的酒品 |
| `kaleidoscope_tavern:cocktail_ingredient_brown` / `orange` / `light_blue` / `pink` | 物品标签 | 世界名酒新增的 4 种调酒色系标签（已通过原生数据包并入 `#kaleidoscope_tavern:cocktail_ingredient`） |
| `kaleidoscope_tavern:sittable` | 方块标签 | 标记 16 色高脚方凳为可坐家具 |
| `minecraft:mineable/axe` / `minecraft:mineable/pickaxe` | 方块标签 | 指定木质酒柜用斧、金属高脚凳用镐挖掘 |

**`kaleidoscope_tavern:cabinet_items` 的 `extend:` 增量挂载机制**：
为了在不修改、不复制基础酒馆文件的前提下把世界名酒的异形/禁止横放瓶型接入基础酒馆的 `kaleidoscope_tavern:cellar_cabinet` 规则，基础酒馆的 `CabinetItems` 解析器支持 `extend:` 字段。`cabinet_additions.yml` 直接示范了这一零复制写法：

```yaml
# configuration/world_liquor/cabinet_additions.yml
kaleidoscope_tavern:cabinet_items:
  kaleidoscope_world_liquor:cellar_cabinet_blocked:
    extend: kaleidoscope_tavern:cellar_cabinet
    blocked:
      - kaleidoscope_world_liquor:bombay_sapphire_gin
      - kaleidoscope_world_liquor:jack_daniel
      - kaleidoscope_world_liquor:absolut_vodka
      - kaleidoscope_world_liquor:maotai
      - kaleidoscope_world_liquor:bamboo_leaf_green_liquor
      - kaleidoscope_world_liquor:kwas_chlebowy
      - kaleidoscope_world_liquor:cool_tea
      - kaleidoscope_world_liquor:sour_plum
      - smc:ice_tea
```

- 带有 `extend: <目标档案ID>` 的条目会在重载时把自身的 `normal`、`irregular`、`blocked`、`display_items` 增量合并进目标档案，完全不覆盖原有白名单。
- 世界名酒自身的 `kaleidoscope_world_liquor:bar_cabinet`（`bar_cabinets.yml`）与 `kaleidoscope_world_liquor:cellar_cabinet`（`cellar_cabinets.yml`）则作为独立档案供世界名酒的 15 种木质/玻璃酒柜引用。

### 🔄 可选外部提供者自动回退（`FallbackProviders`）

世界名酒内置了 6 个上游联动回退物品：`smc:ice_tea`（冰红茶）、`smc:friends_drink`（朋友的酒）、`kaleidoscope_twilight:liangshan_ice_cone`（凉山田筒）、`kita_stuffed_crisp`（喜多夹心脆）、`pochi_pudding`（波奇布丁）、`magic_crispy_corner`（妙脆角）。
- 启动时 `FallbackProviders` 只读扫描 `plugins/CraftEngine/resources/` 下其他已启用的内容包和子包。重复的 `items:` / `blocks:` 可分段声明不同条目；同一 ID 的合并定义、版本条件、模板和工厂交由 CraftEngine 展开后判定。外部配置无法读取时会记录警告并继续扫描，不会因此停用世界名酒；
- 若检测到外部内容包已定义同名物品/资源，插件会自动将内置回退条目迁移至 `kaleidoscope_tavern:inactive_fallbacks` 并将冲突贴图/模型停放至 `inactive-fallback-assets/`，避免重复注册；
- 当外部内容包被移除后，下一次启动会自动从停放区无损恢复，不丢失服主自定义数据。

若启动时出现 `Cannot select World Liquor fallback providers`，请先检查异常中指向的世界名酒自有文件及行列号。`drinks.yml` 和 `freezer.yml` 可能需要写回，因此仍严格检查重复键、复杂键和循环引用；任一文件校验失败时不会写回这两份配置。不要删除 `inactive-fallback-assets/` 或 `.bak` 备份。冰柜行为 `kaleidoscope_tavern:freezer` 由世界名酒注册，若同时提示“未知的方块行为类型”，请先解决世界名酒的启动错误，保留酒馆并完整重启。

**朋友的酒**：酒桶用水、小麦、甘蔗酿造，`unit_time: 2400`，用酒馆空瓶取出。右键有效方块放置，对空气右键饮用；同格可堆叠 1～4 瓶，吧台酒柜、玻璃酒柜和地窖柜均可收纳（不同于冰红茶，不在地窖黑名单）。饮用返还空瓶；品质 1 为饥饿 30 秒，2～6 为微醺 45/30/30/20/10 秒，3～6 另有 `smc:ohh_ye_ye` 187/374/561/748 秒。三份品质至少为 4 的朋友的酒可按原深绿色标签配方调制 `jerk`。回退外观沿用包内 `lafite_1982` 瓶型，使用独立绘制的绿色瓶贴和物品图标，不附带音乐。

外部包可分别提供 `smc:friends_drink` 物品、同名方块或 `show:kaleidoscope_tavern/drink/smc/friends_drink/1`～`4` 展示条目。冰红茶的 `smc:ice_tea` 和 `show:kaleidoscope_tavern/drink/smc/ice_tea/1`～`4` 也按项独立避让。静态定义按项停放，CE 工厂生成的定义在解析阶段避让。外部物品须保留 `kaleidoscope_tavern:cocktail_ingredient_dark_green` 标签和饮用、放置行为；同名方块须使用 `kaleidoscope_tavern:drink` 且 `bottled: true`，才能保留品质与酒柜逻辑。插件不会改写外部定义。切换提供方后重启；若服主自定义过旧版配置，请合并新增条目并更新资源包。

---

## 🎛️ 专属家具、设备与行为（behaviors）配置参考

### 🧊 冰柜 `kaleidoscope_tavern:freezer`

方块 ID：`kaleidoscope_world_liquor:freezer`（`freezer.yml`），对应类 `FreezerBehavior` / `FreezerController`。

```yaml
blocks:
  kaleidoscope_world_liquor:freezer:
    behavior:
      type: kaleidoscope_tavern:freezer
    states:
      properties:
        facing:
          type: 4-direction
          default: north
        open:
          type: boolean
          default: false
```

- **开关盖与制冷流程**：
  - **潜行右键**切换开盖 / 关盖（上方被阻挡时无法开盖）；开盖后可手动灌入最多 `1000 mB` 液体（支持基础酒馆 `BarrelFluids` 容器以及原版 `minecraft:milk_bucket`）并投入最多 **4 格单件原料**；空手右键按槽位倒序取出原料。
  - 原料与液体匹配到配方后，**潜行右键关盖**（或撤去红石信号自动关盖）即启动倒计时冷冻；冷冻期间右键会在 ActionBar 提示剩余秒数。
  - 冷冻完成后开盖右键即可逐件取出；若配方配置了 `carriers:`，则需手持指定容器（如 `minecraft:bowl`）方可取出。
- **水龙头 `TapSink` 联动**：在冰柜正上方安装基础酒馆的酒桶与水龙头，开启水龙头放液时，`KaleidoscopeWorldLiquorPlugin` 注册的 `TapSink` 会自动检测下方开盖且可接液的冰柜并直接注入 `1000 mB` 对应液体（例如葡萄汁、甜浆果汁）。
- **红石与漏斗自动化**：
  - 支持红石充能控制开盖 / 关盖（触发 `BlockRedstoneEvent`）；
  - 实现 `WorldlyContainer`（槽 `0..3` 为输入、槽 `4` 为无容器要求成品的底部漏斗抽取），且输出比较器模拟信号；
  - 接入 `WorldLiquorBlockHud`，搭配统一客户端增强模组可实时显示液量、原料、预览成品与剩余时间。

### 🍷 5 种玻璃酒柜 `*_glass_bar_cabinet`

方块 ID：`oak_glass_bar_cabinet`、`birch_glass_bar_cabinet`、`spruce_glass_bar_cabinet`、`dark_oak_glass_bar_cabinet`、`cherry_glass_bar_cabinet`（`glass_bar_cabinets.yml`）。

```yaml
behavior:
  type: kaleidoscope_tavern:bar_cabinet
  shape_inset: 0
  item_profile: kaleidoscope_world_liquor:bar_cabinet
  wood_type: oak
  glass: true
states:
  properties:
    facing: { type: 4-direction, default: north }
    shape:
      type: string
      values: [single, left, left_1, right, right_1, middle, middle_1, middle_left, middle_right]
      default: single
```

- 复用基础酒馆 `kaleidoscope_tavern:bar_cabinet` 并通过 `glass: true` 启用玻璃酒柜 9 态连接逻辑（区分普通拼接与带框玻璃拼接）；
- 物品燃料属性通过 `$$>=26.3`（`minecraft:cooking_fuel`）与 `$$<26.3`（`settings.fuel_time: 300`）双版本守卫。

### 🪵 5 种吧台酒柜与 5 种窖藏酒柜

| 类型 | 5 种木材变体（`kaleidoscope_world_liquor:*`） | 行为与档案 | 状态属性 |
| --- | --- | --- | --- |
| **吧台酒柜** | `{oak,birch,spruce,dark_oak,cherry}_bar_cabinet` | `type: kaleidoscope_tavern:bar_cabinet`<br>`item_profile: kaleidoscope_world_liquor:bar_cabinet` | `facing(4)` + `position`（`single`/`left`/`middle`/`right`） |
| **窖藏酒柜** | `{oak,birch,spruce,dark_oak,cherry}_cellar_cabinet` | `type: kaleidoscope_tavern:cellar_cabinet`<br>`item_profile: kaleidoscope_world_liquor:cellar_cabinet` | `facing(4)` + `position`（`single`/`left`/`middle`/`right`） |

三类酒柜的 `behavior.shape_inset` 均设为 `0`，使柜顶达到完整方块高度，可支撑杯瓶。保留旧配置时请同步此项。

> 吧台酒柜可摆放常规小瓶与异形/盛宴类展示品（含 `display_items` 映射）；窖藏酒柜专用于横放瓶装酒，`blocked` 中的特殊瓶型与饮品不可放入。

### 🪑 16 色高脚方凳 `bar_stool_<color>`

方块 ID：`kaleidoscope_world_liquor:bar_stool_<16色>`（`stools.yml`），通过 `FixedChairExtension` 实现基础酒馆的 `StoolVariantExtension` 扩展点。

```yaml
behavior:
  type: kaleidoscope_tavern:stool
  seat:
    position: 0,0.3375,0
    yaw: 180
    limit_player_rotation: false
states:
  properties:
    facing: { type: 4-direction, default: north }
    waterlogged: { type: kaleidoscope_world_liquor:legacy_chair_water, default: "false" }
```

- 固定高度坐姿（不可调整高度），要求**空主手**右键落座（`requireEmptyMainHandWhenStatic() = true`）；
- `waterlogged` 必须声明为 `kaleidoscope_world_liquor:legacy_chair_water`（由 `FixedChairWaterProperty` 在 `onLoad()` 注册，并在 `FixedChairMigration` 自动迁移旧配置），该类型使用 CE 布尔属性，保留历史存档的含水字节和方块状态键。放置物品使用 `kaleidoscope_world_liquor:fixed_chair_item`，在 CE 自动判断含水之后强制新凳为干态；仍允许水桶取走旧水源。自定义放置行为需自行保证该约束。

### 💡 2 款垂灯 `green_pendant_lamp` / `pink_pendant_lamp`

方块 ID：`kaleidoscope_world_liquor:green_pendant_lamp`、`kaleidoscope_world_liquor:pink_pendant_lamp`（`pendant_lamps.yml`）。

- 复用 `kaleidoscope_tavern:pendant_lamp` 行为，使用双格结构属性：`lamp_axis`（`x` / `z`）与 `half`（`lower` 亮度 `13` / `upper` 亮度 `0`）；
- 上半部直接共享基础酒馆的 `auto_state.id: kaleidoscope_tavern/yellow_pendant_lamp_top_ew`（`lamp_axis=x`）与 `kaleidoscope_tavern/yellow_pendant_lamp_top_ns`（`lamp_axis=z`）两个 `higher_tripwire` 槽位，不额外消耗原版绊线状态；
- `pendant_lamps.yml` 同时提供以 `kaleidoscope_tavern:yellow_pendant_lamp` + 对应染料合成 4 盏绿/粉/蓝垂灯的配方。

### 🍸 25 种世界名酒与特调鸡尾酒方块

| 分类 | 配置文件 | 数量与说明 |
| --- | --- | --- |
| **瓶装世界名酒方块** | `drinks.yml` | **19 种**可放置方块（`absolut_vodka`、`bacardi_carta_blanca`、`bamboo_leaf_green_liquor`、`bombay_sapphire_gin`、`cool_tea`、`dassai`、`smc:ice_tea`、`smc:friends_drink`、`jack_daniel`、`johnnie_walker`、`kwas_chlebowy`、`lafite_1982`、`maotai`、`pina_colada`、`skyy_vodka`、`smirnoff_red_vodka`、`sour_plum`、`spiryt_vodka`、`strongbow`），采用 `kaleidoscope_tavern:drink`，支持 1~4 瓶同格堆叠展示；另含 `cola`、`tonic_water` 2 款调酒基液物品。 |
| **固定玻璃杯特调方块** | `cocktails_121.yml` | **7 种**（`around_the_world`、`gin_tonic`、`highball`、`jerk`、`long_island_iced_tea`、`pine_colada`、`shrimp_cocktail`），全部绑定独占原版载体 `minecraft:oxidized_copper_grate[waterlogged=false/true]`；杯型按杯底、杯脚和杯身分别计算。启用客户端增强后优先使用逐位置碰撞数据，独占载体的旧版统一杯形仅作回退。 |

> 所有可饮用物品均通过 `events` 挂载 `conditions: ['!kaleidoscope_world_liquor:enabled']` 的消费守卫（`ConsumptionGuards`），避免插件未启用时误食造成无效果消耗。

瓶身、瓶颈与杯型通过基础酒馆的 `registerDrinkShapes` 注册，按实际数量和朝向旋转；更新时需配套升级基础酒馆及客户端增强。

瓶装酒和杯装特调均可直接右键有效方块放置，对空气右键饮用，无需潜行。同种瓶装酒可继续右键叠放，杯装特调每格一杯。灌装、酒柜存取和工作站交互仍优先。

### 🖼️ 扩展挂画、唱片与酿造加速附魔

- **8 幅扩展挂画**（`paintings.yml`）：`kaleidoscope_tavern:{bfxm,bmt,ch,cha,chen,dream,qxxy,rabbit}_painting`，均采用 `furniture_item`（支持地面 / 墙面 / 天花板三态四朝向放置），并在 `painting_reframes.yml` 提供 `chen_painting ↔ tartaric_acid_painting` 与 `dream_painting ↔ ysbb_painting` 无序互转配方。
- **酒吧唱片**（`record.yml`）：`kaleidoscope_world_liquor:custom_record`，由 9 瓶 `#kaleidoscope_tavern:alcohol` 无序合成，绑定 `jukebox_playable: kaleidoscope_world_liquor:random_disc`。
- **酿造加速附魔书**（`BrewAccelerator`）：原生附魔 `kaleidoscope_world_liquor:brew_accelerator`（最大等级 1，仅以附魔书存在，铁砧禁止附魔到非书物品）。主手手持该附魔书右键正在酿造的酒桶可将当前酿造品质直接推进 1 级，并触发原版物品组 **2400 tick（120 秒）冷却**。

---

## 🍸 酿造、调酒配方、特调颜色与专属状态效果参考

### 1. 酒桶酿造配方 `kaleidoscope_tavern:barrel_recipes`（`drinks.yml`）

共 19 条，配置格式与基础酒馆一致：

```yaml
kaleidoscope_tavern:barrel_recipes:
  kaleidoscope_world_liquor:barrel/absolut_vodka:
    fluid: minecraft:water
    ingredients:
      - minecraft:wheat
      - minecraft:wheat_seeds
    carriers:
      - kaleidoscope_tavern:empty_bottle
    result: kaleidoscope_world_liquor:absolut_vodka
    unit_time: 2400
```

### 2. 调酒基液与 4 种新色系 `kaleidoscope_tavern:cocktail_ingredients`（`cocktail_ingredients.yml`）

`world_liquor/drinks.yml` 中的 19 款瓶装饮品按官方创造栏设置 `data.pdc` 下的 `kaleidoscope_tavern:brew_level: 6`。CE 直接按 ID 创建（含浏览器、命令及自定义奖励）时使用此默认值；酒桶出酒使用实际批次品质，冰红茶冷藏成凉茶保留原品质，无品质或 0 级不会升为典藏。可乐、汤力水和成品鸡尾酒不套用此默认值。旧库存不自动改写，旧版直接领取的无品质酒请重新领取；自定义过配置时请合并相应字段。外部提供的同名物品仍由其提供方定义。

世界名酒向基础酒馆调酒体系新增 4 个颜色分组（同时覆写基础酒馆的 `mother_snow`、`sakura_wine`、`sunset_glow` 归入对应新色系），并为 19 款瓶装饮品声明 `minimum_quality: 4`（品质等级 4～6 可入摇酒器）与退还容器：

| 色系标签 | RGB（十进制 / Hex） | 默认中文名 |
| --- | --- | --- |
| `#kaleidoscope_tavern:cocktail_ingredient_brown` | `8606770` / `#835432` | 棕色 |
| `#kaleidoscope_tavern:cocktail_ingredient_orange` | `16351261` / `#F9801D` | 橙色 |
| `#kaleidoscope_tavern:cocktail_ingredient_light_blue` | `3847130` / `#3AB3DA` | 淡蓝色 |
| `#kaleidoscope_tavern:cocktail_ingredient_pink` | `15961002` / `#F38BAA` | 粉色 |

### 3. 摇酒器配方 `kaleidoscope_tavern:recipes`（`shaker_recipes.yml`）

共 18 条（涵盖 7 款世界名酒鸡尾酒 + 基础酒馆鸡尾酒的交替色系路由），`ingredients` 支持 `#标签|备选物品ID` 写法：

```yaml
kaleidoscope_tavern:recipes:
  kaleidoscope_world_liquor:shaker/highball:
    station: shaker
    ingredients:
      - '#kaleidoscope_tavern:cocktail_ingredient_yellow'
      - '#kaleidoscope_tavern:cocktail_ingredient_yellow'
      - '#kaleidoscope_tavern:cocktail_ingredient_yellow'
    result: kaleidoscope_world_liquor:highball
    count: 1
    ticks: 100
```

### 4. 冰柜配方 `kaleidoscope_tavern:freezer_recipes`（`freezer.yml`）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `fluid` | 标识符 | 所需液体 ID（如 `minecraft:water`、`minecraft:milk`、`minecraft:lava`、`kaleidoscope_tavern:grape_juice`） |
| `amount` | 整数 | 消耗液量（mB，默认 `1000`） |
| `ingredients` | 字符串列表 | 固体原料列表（最多 4 项，支持物品 ID、标签与 `a\|b` 备选语法，可为空 `[]`） |
| `result` | 标识符 | 成品物品 ID |
| `count` | 整数 | 单批产出数量（默认 `1`） |
| `ticks` | 整数 | 冷冻耗时（tick，默认 `1200`） |
| `texture` | 标识符 | 冷冻成型后的冰面贴图键（需对应 `show:kaleidoscope_tavern/world_liquor/freezer_surface/...` 展示模型） |
| `carriers` | 字符串列表 | 取出成品所需手持容器（可为空 `[]`；非空时漏斗不可自动抽取） |

内置 5 条默认冰柜配方：`ice`（水 → 3 冰，1800t）、`kita_stuffed_crisp`（甜浆果汁+雪球，1200t）、`liangshan_ice_cone`（牛奶+蓝色染料，1200t）、`pochi_pudding`（葡萄汁+黏液球，需 `minecraft:bowl` 取出，1200t）、`obsidian`（熔岩 → 1 黑曜石，1800t）。

### 5. 饮品品质效果配置与 21 种专属状态效果

瓶装饮品按品质等级（`'1'`~`'6'`）配置在 `kaleidoscope_tavern:effects:` 段中，`duration-unit: seconds`（与上游对齐，单位为秒）。全部 21 种世界名酒自定义状态效果由 `WorldLiquorEffectManager` 统一托管并自动注册进共享核心库 `EffectService`，支持与厨房/基础酒馆的喝牛奶清除、跨插件效果查询与统一 HUD 显示：

| 效果 ID | 类别 / 触发 | 对应酒品（示例） | 核心机制与客户端增强联动 |
| --- | --- | --- | --- |
| `kaleidoscope_world_liquor:reverse_gravity` | 中性 / 持续 | 绝对伏特加 | 反重力与倒置视角；**原版客户端仅保留效果时钟，需搭配 `KaleidoscopeClientEnhanced_Mod`（`liquor_motion_v1` + `reverse_gravity_prediction/gated_v1`）启用完整反重力运动与倒置渲染** |
| `kaleidoscope_world_liquor:captain_gift` | 有益 / 持续 | 生命之水伏特加 | 水面行走（`NativeWaterWalking`）；非玩家生物原版生效，**玩家端需 `KaleidoscopeClientEnhanced_Mod`（`captain_collision_v1` + `captain_prediction/tracked_v1`）启用水面碰撞预测** |
| `kaleidoscope_world_liquor:treasure_sense` | 有益 / 持续 | 百加得白朗姆 | 扫描 24 格内未开启战利品箱与矿车；原版客户端通过私有包级 `ItemDisplay` 线框高亮，装有 `KaleidoscopeClientEnhanced_Mod` 时升级为 `treasure_sense/v1` 客户端原生透视高亮 |
| `kaleidoscope_world_liquor:hostile_detection` | 有益 / 持续 | 深蓝伏特加 | 32 格内敌对生物个人透视发光（按需挂载 Netty 通道）；装有 `KaleidoscopeClientEnhanced_Mod` 时走 `hostile_detection/self_v1` 零拦截客户端本地渲染 |
| `kaleidoscope_world_liquor:multi_jump` | 有益 / 持续 | 孟买蓝宝石金酒 | 空中多段跳且默认免摔；可关闭 `balance.multi-jump.fall-immunity`；装有 `KaleidoscopeClientEnhanced_Mod` 时由 `multi_jump_prediction/self_v1` 提供本地零延迟起跳预测 |
| `kaleidoscope_world_liquor:boating_master` | 有益 / 持续 | 椰林飘香 | 划船显著提速；装有 `KaleidoscopeClientEnhanced_Mod` 时通过 `boating_master/self_v1` 客户端本地平滑加速 |
| `kaleidoscope_world_liquor:frost_walker` | 有益 / 持续 | 凉茶 | 无需附魔靴即可行水结霜冰 |
| `kaleidoscope_world_liquor:beheading` | 有益 / 持续 | 杰克丹尼 | 默认可对玩家生效；攻击概率 `min(1, 0.04 + 0.03 × amplifier)` 触发斩首，击杀后掉落可用头颅，排除列表由 `beheading.yml`（`kaleidoscope_tavern:beheading`）配置（默认排除末影龙、凋灵、监守者） |
| `kaleidoscope_world_liquor:luck` | 有益 / 持续 | 獭祭 | 全局战利品表重抽增幅，概率由 `loot.yml`（`kaleidoscope_tavern:world_liquor_loot`）的 `chance` 控制（默认 `0.25`），兼容原版与 CE 战利品表 |
| `kaleidoscope_world_liquor:treasure_guide` | 有益 / 持续 | 尊尼获加 | 击杀非玩家生物与采集矿石/作物概率 `min(1, 0.15 + 0.05 × level)` 触发双倍掉落 |
| `kaleidoscope_world_liquor:ground_crit` | 有益 / 持续 | 格瓦斯 | 地面近战概率 `min(1, 0.2 + 0.1 × level)` 触发 1.5 倍暴击 |
| `kaleidoscope_world_liquor:tequila` | 有益 / 持续 | 酸梅汤 | 单次受击伤害上限锁定为最大生命值的 `max(0.4 - 0.05 × amplifier, 0.05)`（默认） |
| `kaleidoscope_world_liquor:continuous_heal` | 有益 / 持续 | 金汤力 | 持续回复生命值（默认每 tick 一次，回复量 `amplifier + 1`） |
| `kaleidoscope_world_liquor:double_damage` | 有益 / 持续 | 椰林飘香（特调） | 攻击概率 `0.2 + 0.2 × level` 造成双倍伤害并播放暴击粒子与音效 |
| `kaleidoscope_world_liquor:creative_flight` | 有益 / 持续 | 嗨棒 | 「那个，我也想喝喝看」30 秒临时飞行，受 `config.yml` 的 `world_liquor.creative_flight_enabled` 总开关保护（默认 `false`） |
| `kaleidoscope_world_liquor:crazy` | 中性 / 即时 | 环游世界 | 按原版 1.21.1 固定顺序一次性施加全部 39 种原版药水效果（10 秒） |
| `kaleidoscope_world_liquor:explosion` | 中性 / 即时 | 混蛋 | 在饮用者位置立即触发威力 `3 + amplifier` 的 TNT 爆炸 |
| `kaleidoscope_world_liquor:level_boost` | 有益 / 即时 | 鲜虾鸡尾酒 | 立即增加 `3 + 3 × amplifier` 级经验等级 |
| `kaleidoscope_world_liquor:respawn` | 有益 / 即时 | 长岛冰茶 | 跨维度异步安全搜点并传送回玩家重生点，传送后附加 15 秒饥饿 |
| `smc:elbow_strike` | 有益 / 持续 | 冰红茶 | 每级增加 `0.25` 攻击击退，最高 `+0.75`，保留击打音效。使用 `/minecraft:effect clear <目标>` 可一并清除原版与自定义效果 |
| `smc:ohh_ye_ye` | 有益 / 持续 | 朋友的酒 | 同步 `ohh_ye_ye/tracked_v1` 供客户端增强模组触发专属动作表现 |

> 客户端增强协议清单声明于 `META-INF/kaleidoscope/KaleidoscopeWorldLiquorPlugin.channels`（共 10 条频道），与公开模组 [**KaleidoscopeClientEnhanced_Mod**](https://github.com/KaleidoscopePluginStudio/KaleidoscopeClientEnhanced_Mod)（支持 MC `1.21–26.3`）开箱即用。

---

## 🛠️ 常见改动怎么做

### 1. 向基础酒馆 / 世界名酒酒窖柜追加黑名单或白名单

无需修改基础酒馆文件，直接在 `world_liquor/cabinet_additions.yml` 中使用 `extend:` 追加即可：

```yaml
kaleidoscope_tavern:cabinet_items:
  my_server:extra_cellar_rules:
    extend: kaleidoscope_tavern:cellar_cabinet
    normal:
      - mypack:vintage_wine
    blocked:
      - mypack:tall_bottle
    display_items:
      mypack:vintage_wine: show:mypack/vintage_wine_1
```

保存后执行 `/ce reload all` 生效。

### 2. 新增或修改冰柜配方

在 `world_liquor/freezer.yml` 的 `kaleidoscope_tavern:freezer_recipes:` 下新增一条配置（若需使用现有冰面贴图，直接复用 `kaleidoscope_world_liquor:block/ice` 或 `block/snow` 即可免建模型）：

```yaml
kaleidoscope_tavern:freezer_recipes:
  kaleidoscope_world_liquor:iced_berry_cup:
    fluid: kaleidoscope_tavern:sweet_berries_juice
    amount: 1000
    ingredients:
      - minecraft:sugar
      - minecraft:ice
    result: kaleidoscope_world_liquor:cool_tea
    count: 1
    ticks: 900
    texture: kaleidoscope_world_liquor:block/snow
    carriers:
      - kaleidoscope_tavern:empty_bottle
```

### 3. 调整饮酒效果时长或新增名酒配方

- **调整效果**：编辑 `world_liquor/drinks.yml` 或 `cocktails_121.yml` 中 `kaleidoscope_tavern:effects:` 对应酒品 ID 下的 `levels`（瓶装饮品为 `'1'..'6'`），注意 `duration-unit: seconds` 下 `duration` 单位为**秒**。
- **新增名酒**：参考 `drinks.yml` 补齐 4 个部分——① `items:` 物品与 `1..4` 展示模型（含 `kaleidoscope_tavern:drink` 行为和标签）、② `blocks:` 4 态方块、③ `kaleidoscope_tavern:barrel_recipes:` 酿造配方、④ `kaleidoscope_tavern:effects:` 品质效果；若同时作为调酒基液，再于 `cocktail_ingredients.yml` 补充容器与 `minimum_quality`。

### 4. 调整斩首 Boss 排除列表与幸运重抽概率

- **斩首排除**（`world_liquor/beheading.yml`）：在 `bosses:` 列表增删实体 ID 或 `#标签`（如 `#c:bosses`）：
  ```yaml
  kaleidoscope_tavern:beheading:
    kaleidoscope_world_liquor:beheading:
      bosses:
        - minecraft:ender_dragon
        - minecraft:wither
        - minecraft:warden
        - minecraft:elder_guardian
  ```
- **幸运重抽概率**（`world_liquor/loot.yml`）：将 `chance:` 调整为 `0.0` ~ `1.0` 之间的数值（默认 `0.25`）。

### 5. 开启或关闭嗨棒创造飞行

编辑 `plugins/KaleidoscopeWorldLiquorPlugin/config.yml`，将 `world_liquor.creative_flight_enabled` 设为 `true`（开启）或 `false`（关闭），执行 `/kwl reload` 立即生效。

---

## 🌐 多语言与进阶文档

- **语言文件**：
  - `resourcepack/assets/kaleidoscope_world_liquor/lang/{zh_cn,en_us}.json` —— 主命名空间物品、方块、效果与提示消息翻译；
  - `resourcepack/assets/smc/lang/{zh_cn,en_us}.json` —— 可选联动回退翻译；
  - `configuration/world_liquor/twilight_lang.yml` —— 4 款联动冰品的 CraftEngine `lang:` 段翻译（`zh_cn` / `en_us`）。
- **相关文档**：
  - [独立构建与旧合并版迁移指南（`docs/MIGRATION_AND_BUILD.md`）](MIGRATION_AND_BUILD.md) —— 独立构建脚本、Maven 本地坐标契约、从历史合并版酒馆迁移的停服备份与 `cocktails_121.yml` 载体自动迁移说明。

## 分模块物品、配方和效果开关

CE 加载后，本插件目录自动生成三份文件。**优先在本插件目录改，执行 `/ce reload all`**。单独重载本插件的 `config.yml` 不会重新编译 CE 配方或食物表。

| 文件 | 改法 |
| --- | --- |
| `items.yml` | 找到完整物品 ID，把 `craftable` 改为 `false` 禁止新制作；`food-effects: false` 禁用插件食用效果。不会创建原本不存在的配方，不回收库存。 |
| `recipes.yml` | 找到完整配方 ID，把 `true` 改为 `false`，仅限制这条路线。若已有旧版 `recipes:` 工作站配置，原文件保留，开关写入 `recipe-switches.yml`。 |
| `effects.yml` | 每个食品 ID 默认是 `[]`，沿用 CE。需要覆盖时替换成列表，字段为 `effect` 和 `duration-ticks`、`amplifier`、`probability` 中的至少一项；分档表可指定 `quality: 1..6`。支持的状态看条目前注释与原表。 |

本地文件顶层直接写完整 ID，不要加 `items:` 等外层节点。新增 ID 在 CE 重新加载后自动追加，不重排旧项，不清除退役 ID。`items.yml` 旧条目会补齐缺少的开关（默认 `true`），保留原有值和注释。重载遇到非法字段或值时，只保留出错文件上次有效的规则；首次启动没有有效历史时按默认规则处理。删除整份文件会恢复该文件的默认值。不要把旧的全局列表格式直接复制到模块文件。

### 单件物品的七个开关

以下为格式示例，实际使用时修改已生成的对应 ID，不要重复添加同名条目：

```yaml
example:food:
  enabled: true          # 整件物品的插件功能总开关
  craftable: true        # 新制作，不影响库存
  usable: true           # 手持右键使用，也控制下面的食用、放置、主动能力
  consumable: true       # 允许食用或饮用
  placeable: true        # 允许玩家放置方块、家具和已接入的摆盘
  food-effects: true     # 插件食用效果，不改原版食物组件
  special-effects: true  # 已接入的额外能力，不等同于食用效果表
```

所有字段默认 `true`。只禁制作时改 `craftable`；允许摆放但不准食用时只关 `consumable`；保留饮食和摆放、仅关闭额外能力时改 `special-effects`。`enabled: false` 同时关闭制作、右键、食用、摆放和插件效果，**不会**注销 CE 的 ID、清空库存、删除世界内已有方块或移除玩家已有状态。取回已有成品不属于新制作。通用开关不拦截第三方直接改世界、命令发放、原版装备属性、普通近战或全部自动化；没有对应能力的物品不会因为 `true` 得到新玩法。

`special-effects` 只对使用了共享判定的特殊机制生效，例如包子投掷、烤串特殊被动、酒品溅射、玩偶投掷。已放置的容器与设备继续按各自规则处理库存与取回。`usable: false` 不会自动禁止新制作；不需要两个功能时请同时关闭 `craftable` 或使用 `enabled: false`。全局 `gameplay.yml` 的 `items` 列表也支持相同七项，但仍使用 `- id: ...` 列表格式。修改后执行 `/ce reload all`。

厨房 `gameplay.yml` 中已有的全局配置不需要迁移。任一禁令都生效，`true` 不会重新开启另一个文件已禁止的功能。效果先匹配精确品质，再匹配无档位；完全相同的目标以全局覆盖为准。原料、产量、加工时间、原版食用组件和新增状态仍在 CE 修改。

## 单件物品能否制作、效果与本模块参数

在厨房插件的 `plugins/KaleidoscopeCookeryPlugin/gameplay.yml` 中，`items` 按完整物品 ID 设置 `craftable: false` 或 `food-effects: false`。只关某条路线用 `crafting.disabled-recipes`，按产物禁用用 `crafting.disabled-results`。`effects.overrides` 可按物品和已有状态覆盖时长、等级、概率，详见厨房配置手册。禁用制作不删除已有物品，也不限制管理员发放。修改后执行 `/ce reload all`。

以下是本插件 `config.yml` 中的默认参数。已有文件缺项时使用默认值；请合并到原有同名段，不要重复顶层键。一般修改后执行 `/ce reload all`。

```yaml
brew-accelerator:
  cooldown-ticks: 2400  # 0~53568000 tick；0 不新增冷却，不影响管理员命令
balance:
  continuous-heal:
    interval-ticks: 1   # 1~72000 tick
    per-level: 1.0      # 0~1024
    maximum: 1024.0     # 0~1024
  tequila:
    minimum-cap-fraction: 0.05  # 0.05~1
  beheading:
    allow-players: true
    max-chance: 1.0             # 0~1
  multi-jump:
    fall-immunity: true
  elbow-strike:
    per-level: 0.25             # 0~10
    maximum: 0.75               # 0~10
```

冷却范围 `0..53568000` tick；设为 `0` 不再添加新冷却，不会清除已经生效的冷却。`balance` 各子项详表见 [服主配置字段表](SETTINGS.md)。
