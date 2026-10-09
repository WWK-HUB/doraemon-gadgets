# 跨 MOD 兼容性报告

日期：2026-10-09。交付版本：`doraemon_gadgets 0.17.0`，网络协议 **18**，客户端和服务端都需更新。

## 工程基线与数据保护

- Minecraft **1.20.1**，Forge **47.4.10**，Java **17**，Gradle **8.10.2**，ForgeGradle **6.0.54**，官方 1.20.1 mappings；技术栈及 Mod ID 未改变。
- 改动前构建和 **232 项 GameTest** 通过。现有事件、物品 NBT/Forge Capability、实体 ForgeData、SavedData、网络校验和 Mixin 为通用兼容基础。1.20.1 没有后来版本的 ItemStack Data Components API，完整数据通过本版本 ItemStack 保存/加载接口处理。
- 原有物品、实体注册 ID 和存档结构保留；新增乐团自定义效果 ID 为可选字段，原三种效果及旧配置继续可用。任意门保留原维度 ID，失效目标安全拒绝。
- 与改动前副本比较，`assets/` 中除两份语言 JSON 外的 **68 个资源文件逐字节未变**。`image/` 原素材未编辑，未新增配方，README、AGENTS.md 未改。
- 测试使用 `build/` 下独立世界，未打开或修改用户游戏存档。测试内容只在 GameTest 启动参数开启时注册，普通游戏不加入测试物品或生物。

## 13 种道具审计与处理

| 道具 | 通用兼容处理及边界 |
|---|---|
| 竹蜻蜓 | 头盔判断改为标准 HEAD 装备槽，支持第三方常规头部装备；安装/拆卸保留原装备数据。Curios 额外头槽接入已有佩戴、飞行及显示判断。原升力参数保留；全面改写飞行或相机的 MOD 未保证兼容。 |
| 空气炮 | 原实现已按 LivingEntity、实际 AABB、`hurt` 和标准伤害/击退事件处理，没有原版类型白名单，保留实现。独立护盾、非标准多部件伤害系统待专项适配。 |
| 任意门 | 识别服务器实际注册的维度，允许跨维度绑定/配对/真实传送；远端门查询和清理使用各自维度。安全出口依据实际碰撞尺寸；执行前重新验证目标、进入维度事件及访问权限。原区块票据释放和失败清理保留。特殊维度私有进入条件须目标 MOD 接入公开事件。 |
| 穿透环 | 保留基于碰撞形状的原有路径搜索；增加不可穿透 Tag，以及实际穿透路径和出口的访问检查。原方块不替换、两端关联及单份物品回收保留；自定义碰撞/传送引擎待适配。 |
| 百宝袋 | 现有 ItemStack 保存/加载及匹配机制已保留完整 NBT、ForgeCaps、附魔及堆叠上限；新增异命名空间物品回归验证。胸甲安装改为标准 CHEST 装备槽，支持第三方常规胸部装备，保留装备原数据和禁止嵌套规则。 |
| 取物皮包 | 第三方库存优先使用 IItemHandler，逐次模拟/实际提取，尊重拒绝和限量；普通 Container 保留原生提取/开启检查。移除普通区域方块的原版命名空间限制，复杂 BlockEntity 保守拒绝。标准世界流体以真实注册 ID、源方块和桶识别，来源真实移除并放置同种流体，失败回滚；机器储罐专用液体待适配。生物保留完整实体 NBT、UUID，并排除多部件目标。 |
| 放大灯 | 普通 LivingEntity 使用原尺寸事件、属性和客户端缩放；空间预测改为依据实时包围盒，计入其他尺寸贡献；新增多部件及黑名单拒绝。仅修改本 MOD 自有状态和固定属性修饰符。独立渲染器、独立缩放引擎待验证。 |
| 缩小灯 | 与放大灯共用上述机制，恢复只撤销本 MOD 的缩放贡献；原动画、属性联动和同步保留。Pehkui 专项适配未交付，原因见下表。 |
| 适应灯 | 保留水下、岩浆、火焰、细雪、黑暗效果；新增环境伤害 Tag 和独立环境适配接口。Cold Sweat、Tough As Nails 使用公开温度接口和原生伤害事件，结束后恢复计算；不填充口渴、饥饿或清空第三方完整状态。 |
| 桃太郎饭团 | 普通 LivingEntity 通用绑定、主人 UUID 持久化，拦截对主人的标准攻击；能力分为不支持/绑定/骑乘，Tag 控制绑定和骑乘。第三方实体已提供原生控制乘客，或被 native_riding Tag 指定时，保留其座位及运动。Boss、多部件保守拒绝；不自动推断所有飞行/游泳实体的专用控制。 |
| 石头帽 | 原标准 Mob 目标事件和主动目标清理已经通用，保留实现。绕过标准目标系统的感知/脚本 AI 待专项适配。 |
| 交响气氛乐团 | 音乐、跟随和原三种 Buff 保留；按注册 ID 与 Tag 增加可选效果，按受众 Tag 扩展到第三方 LivingEntity，调用原生 addEffect 尊重免疫。默认受众仍为玩家。自定义效果失效时回退，保存的 ID 保留。 |
| 重力油漆 | 对第三方普通完整碰撞立方体继续支持，增加允许/禁止 Tag 和访问检查；六方向物理、摄像机、品红覆盖及掉落物逻辑保留，只作用于 Player/ItemEntity。楼梯、台阶及任意非完整面仍不支持；全面替换重力/移动引擎的 MOD 明确标记冲突。 |

优先修复了跨维度、库存提取约束、物品/流体身份、数据保留和可选类加载；已有通用实现不重新编写。

## 专项适配与候选状态

| 目标及核验版本 | 状态 | 实际范围 |
|---|---|---|
| Cold Sweat **2.4.3.2** | 已实现，真实 MOD 服务端测试通过 | 温度事件提供冷/热抗性及阻尼，阻止核心温度偏离继续扩大并允许恢复；Buff 内抑制该 MOD 注册的冷/热伤害，结束后恢复。 |
| Tough As Nails **9.2.0.171**；GlitchCore **0.0.1.1** 为其依赖 | 已实现，真实 MOD 服务端测试通过 | 原生玩家温度修正为 NEUTRAL，抑制原生过热伤害，效果结束后恢复目标温度及伤害。保留原温度历史和口渴机制。 |
| Curios **5.14.1+1.20.1** | 已实现，真实 MOD 服务端测试通过 | 竹蜻蜓可装备额外 head 槽，使用公开 ICurio/库存接口；原头盔保持原位，取下后停止额外佩戴识别。实际客户端外观及飞行手感待验收。 |
| Patchouli **1.20.1-85-FORGE** | 已有功能改为可选，组合启动回归通过 | 缺失或其他未验证版本时，图鉴提示不可用，其他道具可运行。没有实际客户端书籍页面验收。 |
| Mekanism **1.20.1-10.4.16.80**（ModList 显示 10.4.16） | 组合启动/原道具回归通过；辐射保护暂未支持 | 公开 API 可读写剂量，但未核验到适合 Buff 生命周期的实体临时屏蔽入口。未清空剂量、改写第三方私有状态或引入辐射 Mixin。 |
| Pehkui **3.8.2+1.20.1-Forge、3.7.12** | 开发启动存在明确冲突；专项适配暂未支持 | 两个版本均在 Forge 47.4.10 开发环境的上游 ScreenHandlerMixin 注入阶段失败，本 MOD 适配初始化前即中止。此结果不能推断所有正式环境都失败；正式打包服务器未验证。未交付未经验证的缩放适配器。 |
| Accessories / Trinkets | 因版本/Loader 组合未核验，暂未支持 | Accessories 的所查 1.20.1 候选为 NeoForge 及附属依赖组合；Trinkets 未核验匹配的 Forge 发布。已实现的额外装备路径为 Curios。 |
| Alex's Mobs / Create | 未安装真实 MOD 测试；通用接口覆盖，专项待适配 | 异命名空间测试实体、双接口机器库存、世界流体验证了通用路径，不能代替这两个 MOD 的实际组合验收。 |
| gravitychanger / gravity_api / walljump | 安装时记录物理重叠冲突；未做组合测试 | 不启用未经验证的移动/相机适配，不保证同时全面修改重力的引擎互相兼容。 |

第三方缺氧、特殊空气和辐射的完整生存状态机制仍待对应 API 适配。`environmental_damage` Tag 只能拦截标准伤害事件，不能保证抑制氧气计量、屏幕效果或其他第三方状态计算。

版本入口使用严格的已验证版本范围；其他版本记录 `UNSUPPORTED_VERSION`，不解析其专属 API 类。日志另记录 `ABSENT / DISABLED / ENABLED / FAILED / PENDING / CONFLICT`。所有目标为可选依赖，只有 Forge/Minecraft 为必需；第三方 API 为 compileOnly，不打包进成品。运行时先检测配置、MOD 和版本，再按字符串加载隔离的适配器类，初始化异常记录原因。第三方 MOD 自身在适配初始化前崩溃不能由该层兜底。

## 规则与开关

启动生成 `config/doraemon_gadgets-compat.toml`：

```toml
[adapters]
coldSweat = true
toughAsNails = true
curios = true
```

更改后重启。COMMON 配置不自动同步，客户端与服务端保持相同开关；Curios 关闭后不提供佩戴识别，保留槽位数据资源，避免主动抹掉已存物品。

规则可由数据包扩展并 `/reload`，不需重新编译。路径均在 `data/doraemon_gadgets/tags/` 下：

| 子目录 | Tag 文件名（均为 `.json`） |
|---|---|
| entity_types | momotaro_bind_allowed、momotaro_bind_denied、momotaro_ride_allowed、momotaro_ride_denied、momotaro_native_riding、retrieval_entity_denied、scale_denied、orchestra_buff_targets |
| blocks | retrieval_storage_allowed、retrieval_storage_denied、retrieval_block_denied、impenetrable、gravity_paint_allowed、gravity_paint_denied、unsafe_destination |
| damage_type | environmental_damage |
| mob_effect | orchestra_extra_effects |

allow Tag 为空时允许符合普通条件的目标；非空时限定允许类型，deny 优先。Tag 不绕过 Boss/多部件排除、复杂方块实体限制、实际碰撞和服务器权限检查。受众/额外效果默认不增加普通游戏内容；资源内的 optional 测试 ID 在正常游戏未注册时忽略。

例：在世界数据包中添加 `data/doraemon_gadgets/tags/entity_types/momotaro_bind_denied.json`：

```json
{"replace": false, "values": [{"id": "example_mod:boss", "required": false}]}
```

数据包根目录 `pack.mcmeta` 使用本版本数据格式 `pack_format: 15`。通过 `replace: true` 可重设某个 Tag。乐团额外效果按注册 ID 排序，最多加入 125 种；生效遵循目标实体的效果免疫规则。

访问入口使用世界交互权限、原生方块破坏/放置事件、Container 开启/提取限制和可取消的 `CompatAccessEvent`。该事件提供 STORAGE、RETRIEVE_ENTITY、TAME、TUNNEL、PAINT、TELEPORT 及目标世界/坐标。领地 MOD 可监听它补充自身权限；未监听相关事件的私有领地系统不能自动保证兼容。

## 验证与限制

| 场景 | 结果与证据范围 |
|---|---|
| A：无可选第三方 MOD | 专用 GameTest 服务端已通过 245 项；缺失适配器记录 ABSENT，无第三方类缺失启动错误。 |
| B：单独 Cold Sweat / TAN / Curios | 分阶段各自构建和对应公开 API 测试通过；当时总数分别为 239 / 240 / 241 项，后续新增用例在组合环境复核。TAN 同时安装必需的 GlitchCore。 |
| C：Cold Sweat + TAN + Curios + Mekanism + Patchouli | 245 项通过。三个专项用例调用真实第三方温度事件/原生温度 Tick/Curios 槽位，检查 Buff 结束或取下后的恢复。Mekanism 仅验证共存，不声称辐射适配通过。 |
| 组合安装但关闭三个专项开关 | 245 项通过，Cold Sweat/TAN/Curios 均记录 DISABLED，原道具回归正常；三个专项 API 用例在禁用状态只验证管理入口，不执行增强功能断言。 |
| D：从上述组合保存的同一个测试世界移除全部可选 MOD | 245 项通过；严格断言重启前已存在路径点和门配对。缺失维度/实体引用保留并安全拒绝操作。Forge 有被卸载 MOD 注册映射缺失提示，未擅自补造或重映射第三方内容。 |
| E：服务器 | 多轮真实 Forge 专用 GameTest 服务端启动通过，服务端事件、模拟玩家权限和网络请求回归覆盖。未进行两个真实客户端联机、渲染/GUI/飞行手感/音乐听感验收。 |
| 单元测试和资源 | 14 项 JUnit 测试通过；新增 JSON 解析通过，原资源哈希核验通过。 |

新增用例覆盖：异命名空间装备安装拆卸、完整 ForgeCaps/NBT 存储、相同普通 NBT 不同 Capability 匹配、外部堆叠上限、库存拒绝/限量及权限变化、真实方块移除、流体身份和守恒、生物绑定持久化及主人保护、原生骑乘不覆盖、自定义效果及受众、失效引用，以及跨维度真实传送/事件拒绝/远端清理。模拟第三方测试内容只证明对应标准接口路径，不等于已测试每个真实 MOD。

复核曾出现一次原有 `paintedWallHoldsDroppedItems` 失败（其余 244 项通过）；随后同一代码在独立世界和多 MOD 组合中均重新通过全部 245 项。尚无证据确定偶发失败原因，重力物理实现未因该次结果擅自改写；这个用例仍需关注稳定性。

Gradle `build`、`test`、`runGameTestServer` 已成功；最后的组合禁用复核同样成功，245 项 GameTest、14 项 JUnit 测试通过。编译有原有尺寸事件等废弃 API 警告，未更换版本或重写原缩放系统。成品检查确认未打包第三方 MOD 的 API 类，原有 JarJar 音频及二维码库保留。

构建方式：

```powershell
.\build.ps1 -Tasks build,test,runGameTestServer,--offline,-x,downloadAssets
.\build.ps1 -Tasks runGameTestServer,--offline,'-PcompatTestMods=cold_sweat,toughasnails,curios,mekanism,patchouli',-PcompatTestWorld=matrix,-x,downloadAssets
.\build.ps1 -Tasks runGameTestServer,--offline,-PcompatTestWorld=matrix,-PcompatTestExpectExisting=true,-x,downloadAssets
```

首次使用可选测试依赖若未缓存，去掉 `--offline`。这些运行把生成配置、日志和测试存档留在已忽略的 `build/` 中。成品为 `build/libs/doraemon_gadgets-0.17.0.jar`，使用包含原有音频/二维码库的完整包。

收尾的默认依赖构建两次遇到 Forge Maven TLS 握手失败，发生在 ForgeGradle 初始化联网预检查，编译前中止；此前正常构建及组合禁用复核已成功。核验 ForgeGradle 本地字节码后，最终离线复核仅在单次命令增加 `-Dnet.minecraftforge.gradle.check.certs=false`，跳过其 HEAD 连接预检查，使用已缓存依赖；`build`、`test` 最终 **BUILD SUCCESSFUL（29 秒）**。该参数没有修改 HTTPS 信任机制，也未写入项目或全局配置；不建议将其作为联网下载的默认命令。

兼容逻辑使用事件、现有受限区域扫描和按需库存访问，没有新增每 Tick 全世界扫描。未做大整合包 TPS/内存基准；测试中存在生成区块及并行运行场景的落后 Tick 提示，不能据此保证生产环境性能。卸载第三方 MOD 后，它原有的物品/方块可能由 Minecraft/Forge 处理为缺失或丢弃；本 MOD 保留自己的引用，不保证恢复第三方已丢弃数据。任意门跨维度 GUI、第三方维度实际进入条件、各专用生物动画及复杂移动系统仍需游戏验收。

## 文件改动清单

Java 路径基于 `src/main/java/dev/xiaoye/doraemon/`，下列类名均对应 `.java` 文件。

- 新增 `compat/`：CompatManager、CompatConfig、CompatTags、CompatRules、CompatAccessEvent、EnvironmentCompatAdapter、EquipmentCompatAdapter；`compat/adapter/`：ColdSweatAdapter、ToughAsNailsAdapter、CuriosAdapter、PatchouliAdapter。
- 新增 `test/`：CompatTestContent、CompatGameTests、CompatDimensionGameTests、OptionalCompatGameTests；`test/compat/`：ColdSweatCompatTest、ToughAsNailsCompatTest、CuriosCompatTest。
- 修改入口 `DoraemonGadgets`；`adaptationlight/AdaptationEvents`；`takecopter/TakeCopterData`；`bag/BagData`；`encyclopedia/EncyclopediaItem`。
- 修改 `anywheredoor/`：DoorConfigService、DoorLinkData、DoorPairService、DoorSafety、DoorTravelService；`throughring/`：TunnelSafety、TunnelService。
- 修改 `retrieval/`：RetrievalAreas、RetrievalBagService、RetrievalContainers、RetrievalEntities、RetrievalResources；`scale/ScaleService`；`orchestra/OrchestraEntity`。
- 修改 `momotaro/`：MomotaroEvents、MomotaroInteractions、MomotaroMount、MomotaroRideControlGoal、MomotaroRules；`mixin/`：MomotaroEntityMixin、MomotaroMobControlMixin、MomotaroRavagerMixin、MomotaroSaddleInputMixin、MomotaroShulkerMixin。
- 修改 `client/TakeCopterHeadLayer`、`client/door/DoorScreen`、`client/orchestra/OrchestraScreen`、`client/retrieval/RetrievalBagContainerScreen`；`network/GadgetNetwork`、`network/OrchestraNetwork`。
- 修改 `test/`：DoorIntegrationGameTests、EncyclopediaGameTests、TakeCopterGameTests。
- 新增资源：上列 17 个兼容 Tag；`data/curios/tags/items/head.json`；`data/doraemon_gadgets/curios/entities/take_copter.json`、`curios/slots/head.json`。
- 修改资源：`META-INF/mods.toml`、`assets/doraemon_gadgets/lang/en_us.json`、`zh_cn.json`。修改根目录 `build.gradle`、`gradle.properties`；本报告为唯一新增说明文档。
- 未删除原有源码或资源；Pehkui 调查期间的本次临时适配草稿未作为交付内容保留。

## 新增适配器的步骤

1. 核对目标 1.20.1 Forge 真实发布、依赖和公开 API；先确认缺失/装载/服务端基线。
2. 先复用现有标准接口和 Tag；确需 API 时，在 `compat/adapter/` 添加隔离实现，选择实际需要的接口，不预建空框架。
3. 在 CompatManager 注册已验证版本范围及配置开关，声明可选依赖和 compileOnly；通用入口不引用目标 API 类型。
4. 使用目标公开事件/修正接口，只施加和撤回本 MOD 的贡献，不覆盖第三方状态；明确失败、权限和回滚边界。
5. 加入实际 API 用例，测试缺失、单装、组合、卸载后同存档及专用服务器，再做真实客户端/多人验收，更新本报告。

## 核验来源

- [Forge 1.20.x Capability 文档](https://docs.minecraftforge.net/en/1.20.x/datastorage/capabilities/)、[Curios 官方源码](https://github.com/TheIllusiveC4/Curios)。
- [Cold Sweat 官方源码](https://github.com/Momo-Softworks/Cold-Sweat)、[Tough As Nails 官方源码](https://github.com/Glitchfiend/ToughAsNails)、[Mekanism 官方源码](https://github.com/mekanism/Mekanism)。
- [Pehkui 官方源码](https://github.com/Virtuoel/Pehkui)、[同版本开发环境启动问题 #614](https://github.com/Virtuoel/Pehkui/issues/614)。实际接口另对下载的目标版本 JAR/源码核验，第三方下载文件通过其发布校验值检查。
