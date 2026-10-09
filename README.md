# 哆啦A梦道具合集

Minecraft 1.20.1 的单一 Forge Mod，所有道具共用 `doraemon_gadgets`。当前版本包含 13 种功能道具、未来科技核心和未来科技大百科，均可从创造模式「哆啦A梦道具合集」页获取；工程也已包含生存合成配方。

本说明以当前源码、注册表和资源为准。项目长期开发约定见 [AGENTS.md](AGENTS.md)，其中早期版本的工程状态描述不代表当前功能清单。

## 技术配置

| 配置 | 当前值 |
| --- | --- |
| Minecraft | 1.20.1 |
| Mod Loader / 构建版本 | Forge / 47.4.10 |
| Mod ID | `doraemon_gadgets` |
| Mod 版本 | 0.17.0 |
| 网络协议 | 18，客户端与服务端必须一致 |
| Java | 17 |
| Gradle / ForgeGradle | 8.10.2 / 6.0.54 |
| MixinGradle | 0.7.38 |

版本来自 [gradle.properties](gradle.properties)，构建和打包设置见 [build.gradle](build.gradle)，网络协议见 [GadgetNetwork.java](src/main/java/dev/xiaoye/doraemon/network/GadgetNetwork.java)。目标技术栈固定，不适用于 Fabric、NeoForge 或其他 Minecraft 版本。

## 构建、运行与安装

Windows 在项目根目录使用 PowerShell：

```powershell
# 构建；包含 JUnit 单元测试
./build.ps1

# 启动开发客户端或专用服务端
./build.ps1 -Tasks runClient
./build.ps1 -Tasks runServer

# 无界面的服务端 GameTest
./build.ps1 -Tasks @('runGameTestServer', '-x', 'downloadAssets')
```

[build.ps1](build.ps1) 优先使用项目内 `.tools/jdk17/jdk-17.0.20.1+1`。若本地 JDK 不存在，请安装 JDK 17 并设置 `JAVA_HOME`；也可直接运行 `./gradlew.bat build`。

Linux/macOS 使用 JDK 17：

```bash
bash ./gradlew build
bash ./gradlew runClient
bash ./gradlew runGameTestServer -x downloadAssets
```

Linux 云端和 GitHub Actions 使用 [scripts/build-cloud.sh](scripts/build-cloud.sh)，默认先构建和执行单元测试，再启动服务端 GameTest；需要准备云端 Java 环境时使用 [scripts/setup-cloud.sh](scripts/setup-cloud.sh)。

可安装产物为 `build/libs/doraemon_gadgets-0.17.0.jar`。此 JAR 内含 JLayer MP3 解码库与 ZXing 二维码库；`-slim.jar` 不包含这些运行库，不作为普通安装包。将正式 JAR 放入 Minecraft 1.20.1 + Forge 47.4.10 实例的 `mods/`，替换旧版本；客户端和服务端一起更新，实例中仅保留一份本 Mod。

客户端及开发服务端工作目录为 `run/`。默认 GameTest 每次使用新的 `build/gametest/<UUID>/`，避免不同批次的世界状态相互污染。指定 `-PcompatTestWorld=<名称>` 时改用 `build/gametest-reload/<名称>/`，供存档重启测试复用；`-PcompatTestExpectExisting=true` 用于检查已有样本。

依赖已完整缓存时，可离线构建：

```powershell
./build.ps1 -Tasks @('build', '--offline', '-x', 'downloadAssets')
```

首次构建需要下载 Gradle、Forge 与相关依赖。`-x downloadAssets` 适用于打包和无界面服务端测试，启动客户端仍需要客户端资源。

## 内容与获取

物品统一使用 `doraemon_gadgets:` 命名空间，注册入口见 [GadgetRegistry.java](src/main/java/dev/xiaoye/doraemon/registry/GadgetRegistry.java)。

| 内容 | 物品 ID | 主要用途 |
| --- | --- | --- |
| 竹蜻蜓 | `take_copter` | 头部佩戴、逐 Tick 飞行、头盔安装 |
| 任意门 | `anywhere_door` | 私人路径点、同维度及跨维度双门往返 |
| 穿透环 | `through_ring` | 不替换原墙体的双端穿透通道 |
| 百宝袋 | `bag` | 108 格随身储物、9 个快捷绑定 |
| 取物皮包 | `retrieval_bag` | 容器、生物、区域资源的远程真实取物 |
| 空气炮 | `air_cannon` | 空气弹伤害、击退和命中范围效果 |
| 交响气氛乐团 | `orchestra` | 歌曲播放、跟随/停留、辅助效果 |
| 放大灯 | `enlarging_light` | 逐级放大存活单位，最大 8 倍 |
| 缩小灯 | `shrinking_light` | 逐级缩小存活单位，最小 1/8 倍 |
| 石头帽 | `stone_hat` | 让生物忽略佩戴者，可安装到头盔 |
| 适应灯 | `adaptation_light` | 10 分钟环境适应 |
| 桃太郎饭团 | `momotaro_dumpling` | 驯服、跟随/停留及骑乘伙伴 |
| 重力油漆 | `gravity_paint` | 沿涂漆墙面和天花板移动 |
| 未来科技核心 | `future_technology_core` | 共用合成材料，无主动使用效果 |
| 未来科技大百科 | `future_technology_encyclopedia` | 道具说明、配方、分类、搜索与书签 |

当前有 15 个有序合成配方及对应的配方解锁进度，实际材料与数量以 [recipes/](src/main/resources/data/doraemon_gadgets/recipes) 为准。饭团一次合成产出 8 个，其余配方各产出 1 个。核心由铁锭、红石、金锭和末影珍珠合成。此处描述已有资源，后续是否新增配方仍按用户任务要求执行。

玩家首次取得 `encyclopedia_received` 进度时获赠一本大百科；也可合成或从创造栏获取。阅读 GUI 需要可选依赖 **Patchouli 1.20.1-85-FORGE**；未安装或版本不匹配时仍可启动本 Mod，右键书会提示安装依赖。书内有中英文内容、6 个分类、15 个条目和 106 页，配方页引用实际配方资源。

## 玩家操作

### 竹蜻蜓与石头帽

竹蜻蜓可放入头部装备槽，或在头部槽为空时对空气右键佩戴，也可对完整方块顶面右键放置。放置后可双手空手、潜行右键回收；创造模式直接破坏遵循原版无掉落行为。

穿戴竹蜻蜓后按住跳跃键逐渐升空，松开停止升力；离地且正在提供升力时，WASD 水平助推逐渐达到约 11.224 格/秒。净向上加速度为 0.04 格/tick²，上升速度上限 6.4 格/秒。高速下落需要提前制动，没有全局免摔或悬停开关。水、岩浆、攀爬、乘坐、鞘翅滑翔、睡眠、旁观和已有创造飞行会停用推力；创造测试时先退出原版飞行。

石头帽同样可单独佩戴，让生物忽略佩戴者；其他玩家仍能看见你。主动伤害目标会暴露 5 秒。它不免疫环境或其他伤害。

将普通头盔戴到盔甲架上，主手持竹蜻蜓或石头帽 **Shift + 右键**安装；两者可装在同一头盔上。主手空手 Shift + 右键拆卸，同时安装时先拆竹蜻蜓，再拆石头帽。安装使用原头盔上的 NBT，保留头盔与附件数据。单独佩戴的竹蜻蜓、石头帽不提供护甲值。

### 任意门

对有支撑的地面顶面放置两格高的门。放置者 **Shift + 右键**打开设置，记录当前门位置为私人路径点，填写名称和备注；在另一扇门的设置中左键选择路径点绑定。普通右键使用，服务端检查目的地、生成配对门后传送，两端可往返。

当前实现支持同维度和跨维度路径点，包含服务端已存在的模组维度。目标维度缺失、传送事件被取消或出口不安全时取消操作。活动配对禁止改绑，需先回收；配置权和私人路径点归放置者，已建立的连接允许其他玩家通行。删除路径点不会拆散既有配对。

破坏一端会同步清理另一端；生存模式最多返还一个门，创造直接破坏不掉落。乘坐、载客或睡眠时需先退出相应状态再传送。

### 穿透环

手持 **Shift + 右键**设置当前物品的穿透厚度：默认 16，范围 1～100；0 表示自动搜索，最多 100 格。普通右键墙面或地面安装，不支持直接对方块底面安装；范围内选择最近的安全出口，基岩阻断完整路径。

沿通道方向移动并接触环即可穿越；原墙体不替换，出口每次重新检查玩家空间。左键拆掉任一端，两端同步消失，仅主动拆除侧返还一件完整物品，并保留厚度设置。创造放置也消耗一件。修改已放置通道的厚度需先回收、设置再放置。

### 百宝袋

普通右键打开 108 格储物区（两页，每页 54 格）及顶部 9 个绑定槽。拿起物品左键点绑定槽设置引用，右键清除；绑定匹配物品与完整 NBT，不移动物品。

界面外按 **Shift + 1～9** 取出或放回绑定道具；主手已有其他物品时先尝试存入同一袋子，空间不足则取消整个操作。普通数字键仍切换快捷栏。袋子可穿在胸甲槽、装到胸甲后穿着，或仅携带在物品栏、快捷栏、副手；多个袋子优先使用最近打开且仍随身携带的袋子，再按穿着、快捷栏、副手、背包顺序选择。

把胸甲装在盔甲架上，手持百宝袋 Shift + 右键安装，主手空手 Shift + 右键拆卸。穿着时生存物品栏有「百宝袋」入口，胸前显示袋子；单独袋子不提供护甲值。禁止存入其他百宝袋或已安装袋子的胸甲。

### 取物皮包

手持 **Shift + 右键**容器并确认名称进行绑定，容器保留原地；Shift + 右键受支持的生物绑定，生物继续留在世界中。对非容器方块依次 Shift + 右键设置角点 A、B，绑定最大 8×8×8 的区域，包含两个角点。

普通右键打开统一目录，汇总多个来源的物品、可取方块、生物和液体。可搜索、刷新，通过「编辑」重命名、确认解绑、筛选单个来源或显示全部来源。左键取一组到光标，右键取半组，Shift + 左键批量取入背包；皮包不提供向来源任意存入物品的入口。

点击生物图标选择目标，再用皮包右键安全地面，将原生物移到目标位置。点击液体图标选择区域来源后，右键方块可连续放置，每次实际移动一格液体源；失败不扣除来源。可用界面的「取消选择」退出放出模式。

所有取物都会重新检查实际来源、身份、数量及权限。容器物品真实扣减，区域方块真实移除，生物真实移动；禁止对象和失效来源无法取出。普通区域取块不支持带方块实体、多格结构等特殊对象，不能绑定玩家或 Boss。取物皮包的绑定与状态按袋子 UUID 保存在世界中，区别于百宝袋的随身储物数据。

### 空气炮与交响气氛乐团

空气炮仅主手右键发射，无需弹药，成功发射冷却 8 tick；水中、游泳或身体接触水时不能开炮。空气弹最大飞行距离 32 格，命中造成伤害和击退，并影响附近目标。支持锋利、亡灵杀手、节肢杀手、击退、火焰附加、抢夺与消失诅咒。

乐团对有空间的方块右键放置，主人 Shift + 右键打开管理界面，添加网易云歌曲链接或进入登录界面。可选择歌曲、上一曲/下一曲、播放/停止、播放模式、辅助效果和收回；演奏期间普通右键切换跟随/停留，收回保留配置。

播放由客户端解析网易云音源并解码 MP3，音量随距离衰减。能否实际播放取决于音源可访问性及账号歌曲权限；源码中有登录入口，不代表在线服务或所有歌曲已经通过本次验证。

### 放大灯、缩小灯与适应灯

三种灯均使用主手：普通右键照射准星真正命中的存活单位，距离上限 10 格，方块阻挡光线；**Shift + 右键**照射自己。

放大灯和缩小灯逐级改变体型，范围为原体型的 1/8～8 倍，使用相反的灯逐级恢复。模型、碰撞箱、装备和骑乘座位随尺寸变化，速度、跳跃等属性较弱联动。末影龙、凋灵等禁止目标不支持，放大需有足够空间。

适应灯给予 10 分钟环境适应，重复照射刷新时长。效果涉及水下呼吸、火焰、岩浆、细雪与黑暗适应；攻击、跌落等伤害仍正常结算。

### 桃太郎饭团

每个饭团有 16 次耐久，不可叠加。主手右键生物喂食，对空气右键投掷命中驯服；新驯服消耗 1 点，投掷时固定消耗 1 点，直接问候自己的伙伴不扣耐久。不能夺取其他玩家的伙伴，目标范围受规则与标签限制。

普通伙伴由主人空手右键骑乘，无需鞍；空手 Shift + 右键切换跟随/停留。用移动键与跳跃控制，Shift 下坐骑，飞行和游泳伙伴支持对应运动。村民、流浪商人保留普通右键交易：空手 Shift + 右键骑乘，手持饭团 Shift + 右键切换跟随/停留。

### 重力油漆

右键完整实心方块的一面涂刷品红油漆，各面独立保存。成功新增一面消耗 1 点耐久，总耐久 384；重复或失败不扣耐久。**Shift + 右键**清除当前面的油漆，不耗耐久。

玩家接触油漆面后，可把墙面或天花板作为主观地面，移动、跳跃及掉落物运动随重力方向改变。当前包括连续表面、一格高差及凸转角的衔接逻辑；需要连通的油漆路径与足够碰撞空间。楼梯、半砖等非完整方块不支持涂刷，离开有效范围恢复普通重力。

## 可选兼容

基础道具不强制依赖其他 Mod。以下版本来自当前 `CompatManager` 的精确版本检查；其他版本会跳过适配，不能据此推断已经兼容。

| 可选 Mod | 启用适配的版本 | 适配范围 |
| --- | --- | --- |
| Patchouli | `1.20.1-85-FORGE` | 打开未来科技大百科 |
| Curios | `5.14.1+1.20.1` | 竹蜻蜓可使用 `head` 饰品槽 |
| Cold Sweat | `2.4.3.2` | 环境适应期间的冷热防护 |
| Tough As Nails | `9.2.0.171` | 环境适应期间调节环境温度，不补充口渴值 |

配置文件 `config/doraemon_gadgets-compat.toml` 提供 Cold Sweat、Tough As Nails、Curios 的适配开关，调整后重启。Patchouli 不使用这些开关。

Pehkui、Mekanism 辐射、Accessories、Trinkets 当前未启用专用适配；源码将 Gravity Changer / Gravity API / Wall Jump 记录为运动或摄像机冲突项，没有为这些系统启用物理适配。标签提供生物、方块、容器等内容的允许/禁止规则，但通用标签和事件接口不等于已经适配所有第三方 Mod 或领地插件。现有详细说明见 [COMPATIBILITY.md](COMPATIBILITY.md)。

开发环境可按需加载可选依赖，例如：

```powershell
./build.ps1 -Tasks @('runClient', '-PcompatTestMods=patchouli,curios')
./build.ps1 -Tasks @('runGameTestServer', '-PcompatTestMods=cold_sweat,toughasnails,curios,patchouli', '-x', 'downloadAssets')
```

`compatTestMods` 是开发运行参数，不会把这些第三方 Mod 打进发布 JAR；实际游戏需单独安装匹配版本及其所需依赖。Tough As Nails 的开发运行依赖 GlitchCore，构建脚本会一起加载。

## 工程结构与数据

| 路径 | 职责 |
| --- | --- |
| `src/main/java/dev/xiaoye/doraemon/DoraemonGadgets.java` | Mod 入口、兼容配置、统一注册和网络初始化 |
| `src/main/java/dev/xiaoye/doraemon/registry/` | 物品、方块、实体、菜单、效果及创造栏 |
| `src/main/java/dev/xiaoye/doraemon/<道具包>/` | 各道具的服务端逻辑、状态和物品交互 |
| `src/main/java/dev/xiaoye/doraemon/client/` | GUI、模型、渲染、输入及客户端音频 |
| `src/main/java/dev/xiaoye/doraemon/network/` | 共用通道上的道具数据包 |
| `src/main/java/dev/xiaoye/doraemon/mixin/` | 重力、缩放、骑乘及相关原版行为接入 |
| `src/main/java/dev/xiaoye/doraemon/compat/` | 可选适配、配置、标签与权限事件 |
| `src/main/resources/assets/doraemon_gadgets/` | 模型、纹理、中英文翻译及百科章节 |
| `src/main/resources/data/doraemon_gadgets/` | 配方、进度、标签、测试结构与百科定义 |
| `src/main/java/dev/xiaoye/doraemon/test/` | Forge GameTest 和可选兼容测试 |
| `src/test/java/` | 飞行物理及音频/登录相关 JUnit 测试 |
| `image/` | 用户提供的原素材，项目资源使用副本 |
| `scripts/` | 资源生成、百科检查与云端构建脚本 |

百宝袋内容和绑定保存在物品 NBT；竹蜻蜓、石头帽、百宝袋安装时把附件数据存入原装备。任意门路径点/配对、穿透环通道、取物皮包绑定、重力油漆等使用世界 SavedData。客户端负责输入和展示，服务端核验关键交互、权限与真实状态变化。

`build/`、`.gradle/`、`.tools/`、运行目录和日志由 [.gitignore](.gitignore) 排除，不作为源码维护。

## 验证方式与验收边界

`build` 编译、检查资源并执行 JUnit；`runGameTestServer` 验证道具逻辑、数据保存、物品守恒、安全出口、重力运动及兼容场景。已有缓存时 Gradle 可能复用测试结果；需要重新执行单元测试可运行：

```powershell
./build.ps1 -Tasks @('test', '--rerun-tasks')
```

百科资源另有检查器，需要 Python：

```powershell
python scripts/check_encyclopedia.py
```

它检查 JSON、中英文键、分类、内部链接和实际配方引用；不会核对所有说明文字与运行逻辑是否语义一致。当前百科的任意门章节仍含早期“仅同维度”文字，实际传送能力以本 README 和当前服务端源码为准。

编译和自动测试通过不代表外观、GUI、音频听感、飞行/骑乘/重力手感或真实多人环境已经验收。这些仍需在客户端和同版本多人实例中实测；默认测试不覆盖未加载的第三方 Mod，也不验证网易云在线服务的可用性。
