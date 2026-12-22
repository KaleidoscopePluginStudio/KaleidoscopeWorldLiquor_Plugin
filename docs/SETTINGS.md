# 世界名酒 · 服主配置字段表

[返回首页](../README.md) · [默认 config.yml](../src/main/resources/config.yml) · [CE 内容、配方、权限与开发手册](CONFIGURATION_GUIDE.md)

编辑 **`plugins/KaleidoscopeWorldLiquorPlugin/config.yml`**。表中点号表示 YAML 层级，例如 `features.food-effects` 是 `features:` 下的 `food-effects:`，不是带点号的键。布尔值写 `true` 或 `false`，不要加引号。20 tick 约为 1 秒。

本模块依赖厨房和基础酒馆，当前对应 `26.12.20` 同版本更新（本模块要求共享库 `API >= 13`，配套核心共享库为 **API 14**）。日常修改执行 `/ce reload all` 并等待工作流完成；表中注明重启的设置除外。只改本模块一般玩法参数也可用 `/kwl reload`，它不能重新编译 CE 内容或厨房的全局规则。旧配置不会自动补齐所有新键；缺项可对照上方默认文件手动合并。

**全系列附魔开关**：厨房 `plugins/KaleidoscopeCookeryPlugin/config.yml` 中的 `features.custom-enchantments` 默认开启，需完整重启。关闭后不再向附魔台、随机战利品与交易池添加酿造加速书，已有书也不能加速酒桶；管理员酿造命令不受影响。已有附魔数据保留。

如需只关这一项，在 `plugins/KaleidoscopeCookeryPlugin/enchantments.yml` 中设 `kaleidoscope_world_liquor:brew_accelerator: false`（移出新增的附魔台、战利品、村民交易池，已有书不再加速；只想停用加速而保留获取，可用本插件的 `features.brew-accelerator-book`），完整重启生效。

## config.yml 逐项说明

### 玩法开关

| 字段路径 | 出厂值 | 类型或范围 | 作用与限制 |
|---|---|---|---|
| `features.brew-accelerator-book` | `true` | 布尔 | 允许用酿造加速附魔书加速酒桶；不影响管理员命令、自然酿造和铁砧限制。 |
| `features.food-effects` | `true` | 布尔 | 世界名酒和联动回退酒的饮用、溅射效果；与基础酒馆独立，不改原版物品组件。 |
| `features.treasure-sense` | `true` | 布尔 | 宝藏感知和相关高亮。 |
| `features.hostile-detection` | `true` | 布尔 | 敌对生物探测和高亮。 |
| `features.reverse-gravity` | `true` | 布尔 | 反重力及对应移动预测。 |
| `features.water-walking` | `true` | 布尔 | 水上行走及对应碰撞预测。 |
| `features.luck-bonus-loot` | `true` | 布尔 | 幸运效果的额外战利品抽取，不更改普通掉落。 |
| `features.furniture-seating` | `true` | 布尔 | 世界名酒固定椅入座，与基础酒馆独立。 |

### `world_liquor`

| 字段路径 | 出厂值 | 类型或范围 | 作用与限制 |
|---|---|---|---|
| `world_liquor.creative_flight_enabled` | `false` | 布尔 | 允许嗨棒相关状态授予临时飞行。默认关闭；关闭时仍显示状态，不授予飞行能力。 |

### 统计与版本提示

| 字段路径 | 出厂值 | 类型或范围 | 作用与限制 |
|---|---|---|---|
| `metrics.enabled` | `true` | 布尔 | 是否在启用插件时启动 bStats 匿名统计。改后重启。 |

### `brew-accelerator`

| 字段路径 | 出厂值 | 类型或范围 | 作用与限制 |
|---|---|---|---|
| `brew-accelerator.cooldown-ticks` | `2400` | 整数 0～53568000 tick | 加速附魔书使用冷却。0 表示不新增冷却，不更改管理员命令。 |

### `balance`

| 字段路径 | 出厂值 | 类型或范围 | 作用与限制 |
|---|---|---|---|
| `balance.continuous-heal.interval-ticks` | `1` | 整数 1～72000 tick | 持续治疗（金汤力）单次回复触发间隔。 |
| `balance.continuous-heal.per-level` | `1.0` | 数值 0～1024 | 持续治疗每级单次回复生命点数。 |
| `balance.continuous-heal.maximum` | `1024.0` | 数值 0～1024 | 持续治疗单次回复生命点数封顶上限。 |
| `balance.tequila.minimum-cap-fraction` | `0.05` | 数值 0.05～1 | 龙舌兰单次受伤比例下限；上限为 `最大生命 × max(此值, 0.4 - 0.05 × amplifier)`，不放大低伤害。 |
| `balance.beheading.allow-players` | `true` | 布尔 | 是否允许斩首作用于玩家（仍受伤害取消与首领排除限制）。 |
| `balance.beheading.max-chance` | `1.0` | 数值 0～1 | 斩首触发概率封顶上限；`0` 完全禁止触发。 |
| `balance.multi-jump.fall-immunity` | `true` | 布尔 | 多段跳生效期间是否全程免除摔落伤害（不影响空中跳跃段数）。 |
| `balance.elbow-strike.per-level` | `0.25` | 数值 0～10 | 肘击每级攻击击退增量；重载后同步更新实体属性与提示。 |
| `balance.elbow-strike.maximum` | `0.75` | 数值 0～10 | 肘击总攻击击退增量上限。 |

## 命令与权限速查

| 命令 / 权限节点 | 默认归属 | 说明 |
|---|---|---|
| `/kwl status`（别名 `/kworldliquor status`） | 所有玩家 / 控制台 | 查看已加载物品数、冰柜配方数、幸运重抽与能力桥状态。 |
| `/kwl recipes [设备] [页码]` · `/kwlrecipe [设备]` | OP | 打开世界名酒配方中心（需 `kaleidoscope_world_liquor.recipe.browse` 或未显式拒绝时的 `kaleidoscopecookery.recipe.browse.all`）。 |
| `/kwl reload` · `/kwl give <玩家> <物品ID> [数量]` | OP | 重载 `config.yml`（即时刷新饮品提示）或发放本模块物品。 |
| `/kwl brew <add\|max>`（别名 `/ktbrew`、`/brew`） | OP | 将准星 5 格内正在酿造的酒桶品质 `+1`（`add`）或直接拉满（`max`），遵守领地保护且不触发附魔书冷却。 |
| `kaleidoscope_world_liquor.admin` | OP | 允许执行 `/kwl reload`、`/kwl give`、`/kwl brew <add\|max>` 及查看缺失原料详情。 |
| `kaleidoscope_world_liquor.recipe.browse` | OP | 允许浏览本模块配方界面。 |

## 联动设置归属

安装本插件时仍需保留厨房和基础酒馆。本插件没有独立作物，**不用**在本目录创建 `crops.yml`。葡萄的种植和剪收调厨房 `crops.yml`，酒桶容量和雪克杯时序调基础酒馆 `config.yml`。本模块的额外幸运重抽通过 `features.luck-bonus-loot` 开关；CE `world_liquor/loot.yml` 的 `chance` 是 0～1 的概率（默认 0.25），不要把它当成农作物基础倍率。

只关闭临时飞行时，设置 `world_liquor.creative_flight_enabled: false`；注意这里是下划线。只暂停附魔书加速则关闭 `features.brew-accelerator-book`，不必停用酒桶。

## 逐件调整：三个自动生成的文件

首次加载 CraftEngine 后在本插件目录生成。顶层直接写完整 ID，不要加 `items:`、`recipes:` 或 `effects:`。改完执行 `/ce reload all`。新条目会补齐，原有值、注释和退役 ID 保留；本地存在旧结构 `recipes.yml` 时，开关表改用 `recipe-switches.yml`。不要重复声明同名键。

| 文件 / 字段 | 默认 | 改动范围 |
|---|---|---|
| `items.yml` → `enabled` | `true` | 单件总开关。关闭会限制制作、主动使用及表内效果，不清理库存、不注销物品。 |
| `craftable` | `true` | 是否允许新制作该产物，不改变管理员发放、既有库存或取回已完成的产物。 |
| `usable` | `true` | 右键使用的上级开关，关闭时也禁止食用、放置及已接入的主动能力。 |
| `consumable` | `true` | 只开关食用或饮用。 |
| `placeable` | `true` | 只开关放置方块、家具和已接入的摆盘。 |
| `food-effects` | `true` | 控制插件发放的食物效果，不移除基础营养、容器返还或原版物品组件。 |
| `special-effects` | `true` | 已接入的额外能力；没有此能力的物品不会因此新增能力。 |
| `recipes.yml` → `<配方ID>` | `true` | 布尔值。`false` 仅禁一条制作路线，不是禁整个产物。 |
| `effects.yml` → `<物品ID>` | `[]` | 效果覆盖列表；空列表沿用原表，并非禁用。 |

`effects.yml` 的每行覆盖写在目标物品下面：`effect` 是必填的已有状态 ID；`quality` 可选，仅分档表使用 1～6。`duration-ticks`（1～20000000）、`amplifier`（0～255，0 为 I 级）、`probability`（0～1）至少填一个。这里**不写** `item`。同一物品、效果和档位不要重复；精确档整条优先于无档项。修改已有表项不会新增状态机制。

```yaml
# items.yml：只禁制作，保留已有物品的使用；保留同 ID 下其他现有字段。
kaleidoscope_world_liquor:maotai:
  craftable: false
```

出现禁令时，模块、物品和全局中任一处的禁止都会生效，其他位置的 `true` 不能绕过。全局规则位于 `plugins/KaleidoscopeCookeryPlugin/gameplay.yml`，同一目标同一档位的全局效果覆盖优先。文件校验失败时保留该文件上次有效的规则，首次无历史时用默认值。

全局参数见[厨房配置说明](https://github.com/KaleidoscopePluginStudio/KaleidoscopeCookery_Plugin/blob/main/docs/SETTINGS.md)和[酒馆酿造说明](https://github.com/KaleidoscopePluginStudio/KaleidoscopeTavern_Plugin/blob/main/docs/SETTINGS.md)。

## 修改原料、配方和资源

CE 内容目录：`plugins/CraftEngine/resources/kaleidoscope_world_liquor/configuration/`。常用入口：`world_liquor/drinks.yml`、`world_liquor/shaker_recipes.yml`、`world_liquor/freezer.yml`、`world_liquor/refrigerating.yml`。

原料、产物和耗时改对应 CE 原表；只禁路线改 `recipes.yml`。先备份，保留 `$$` 版本条件。升级留下 `.new` 时应手动合并，尤其是作物行为和掉落池；修改模型、字体或语言资源还需重新生成并下发资源包。注册和数据包变更按开发手册冷启动。重载后查看控制台并使用新物品、新批次或新植株验收。

## 战斗与移动平衡边界说明

淘金热永远不复制玩家死亡掉落，与 `balance.beheading.allow-players` 开关无关。临时飞行仍须显式开启 `world_liquor.creative_flight_enabled: true`；免死触发时不会撤销飞行，退出创造或旁观模式后会重新核对授权。插件不会接管此前已由其他来源授予的飞行。
