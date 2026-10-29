package dev.xiaoye.doraemon.registry;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.adaptationlight.AdaptationLightItem;
import dev.xiaoye.doraemon.adaptationlight.EnvironmentalAdaptationEffect;
import dev.xiaoye.doraemon.aircannon.AirCannonItem;
import dev.xiaoye.doraemon.aircannon.AirProjectile;
import dev.xiaoye.doraemon.aircannon.AirCannonTuning;
import dev.xiaoye.doraemon.anywheredoor.*;
import dev.xiaoye.doraemon.bag.BagItem;
import dev.xiaoye.doraemon.bag.BagMenu;
import dev.xiaoye.doraemon.retrieval.RetrievalBagItem;
import dev.xiaoye.doraemon.enlarginglight.EnlargingLightItem;
import dev.xiaoye.doraemon.enlarginglight.ShrinkingLightItem;
import dev.xiaoye.doraemon.encyclopedia.EncyclopediaItem;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintItem;
import dev.xiaoye.doraemon.equipment.HeadAttachmentRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import dev.xiaoye.doraemon.momotaro.MomotaroDumplingItem;
import dev.xiaoye.doraemon.momotaro.MomotaroDumplingProjectile;
import dev.xiaoye.doraemon.orchestra.OrchestraEntity;
import dev.xiaoye.doraemon.orchestra.OrchestraItem;
import dev.xiaoye.doraemon.stonehat.StoneHatItem;
import dev.xiaoye.doraemon.throughring.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import dev.xiaoye.doraemon.takecopter.TakeCopterBlock;
import dev.xiaoye.doraemon.takecopter.TakeCopterBlockEntity;
import dev.xiaoye.doraemon.takecopter.TakeCopterItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class GadgetRegistry {
    private static final DeferredRegister<EntityType<?>> WORLD_ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, DoraemonGadgets.MOD_ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, DoraemonGadgets.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, DoraemonGadgets.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, DoraemonGadgets.MOD_ID);
    public static final RegistryObject<RecipeSerializer<HeadAttachmentRecipe>> HEAD_ATTACHMENT_INSTALL = RECIPES.register("head_attachment_install", () ->
            new SimpleCraftingRecipeSerializer<>((id, category) -> new HeadAttachmentRecipe(id, category, false)));
    public static final RegistryObject<RecipeSerializer<HeadAttachmentRecipe>> HEAD_ATTACHMENT_REMOVE = RECIPES.register("head_attachment_remove", () ->
            new SimpleCraftingRecipeSerializer<>((id, category) -> new HeadAttachmentRecipe(id, category, true)));
    public static final RegistryObject<RecipeSerializer<dev.xiaoye.doraemon.bag.BagAttachmentRecipe>> BAG_ATTACHMENT_INSTALL = RECIPES.register("bag_attachment_install", () ->
            new SimpleCraftingRecipeSerializer<>((id, category) -> new dev.xiaoye.doraemon.bag.BagAttachmentRecipe(id, category, false)));
    public static final RegistryObject<RecipeSerializer<dev.xiaoye.doraemon.bag.BagAttachmentRecipe>> BAG_ATTACHMENT_REMOVE = RECIPES.register("bag_attachment_remove", () ->
            new SimpleCraftingRecipeSerializer<>((id, category) -> new dev.xiaoye.doraemon.bag.BagAttachmentRecipe(id, category, true)));
    public static final RegistryObject<RecipeSerializer<dev.xiaoye.doraemon.minidora.MiniDoraMaintenanceRecipe>> MINI_DORA_MAINTENANCE = RECIPES.register("mini_dora_maintenance", dev.xiaoye.doraemon.minidora.MiniDoraMaintenanceRecipe.Serializer::new);
    public static final RegistryObject<Item> FUTURE_TECHNOLOGY_CORE = ITEMS.register("future_technology_core", () -> new Item(new Item.Properties()));
    public static final RegistryObject<EncyclopediaItem> FUTURE_TECHNOLOGY_ENCYCLOPEDIA = ITEMS.register("future_technology_encyclopedia", EncyclopediaItem::new);
    public static final RegistryObject<dev.xiaoye.doraemon.hirarimantle.HirariMantleItem> HIRARI_MANTLE =
            ITEMS.register("hirari_mantle", dev.xiaoye.doraemon.hirarimantle.HirariMantleItem::new);
    public static final RegistryObject<dev.xiaoye.doraemon.minidora.MiniDoraItem> MINI_DORA = ITEMS.register("mini_dora", dev.xiaoye.doraemon.minidora.MiniDoraItem::new);
    public static final RegistryObject<EntityType<dev.xiaoye.doraemon.minidora.MiniDoraEntity>> MINI_DORA_ENTITY = WORLD_ENTITIES.register("mini_dora", () ->
            EntityType.Builder.<dev.xiaoye.doraemon.minidora.MiniDoraEntity>of(dev.xiaoye.doraemon.minidora.MiniDoraEntity::new, MobCategory.CREATURE).sized(.6F,.9F).clientTrackingRange(10).updateInterval(2).build("doraemon_gadgets:mini_dora"));
    public static final RegistryObject<AirCannonItem> AIR_CANNON = ITEMS.register("air_cannon", AirCannonItem::new);
    public static final RegistryObject<dev.xiaoye.doraemon.gourmet.GourmetTableclothItem> GOURMET_TABLECLOTH =
            ITEMS.register("gourmet_tablecloth", dev.xiaoye.doraemon.gourmet.GourmetTableclothItem::new);
    public static final RegistryObject<EntityType<dev.xiaoye.doraemon.gourmet.GourmetTableclothEntity>> GOURMET_TABLECLOTH_ENTITY = WORLD_ENTITIES.register("gourmet_tablecloth", () ->
            EntityType.Builder.<dev.xiaoye.doraemon.gourmet.GourmetTableclothEntity>of(dev.xiaoye.doraemon.gourmet.GourmetTableclothEntity::new, MobCategory.MISC)
                    .sized(2F,.38F).fireImmune().clientTrackingRange(10).updateInterval(20).build("doraemon_gadgets:gourmet_tablecloth"));
    public static final RegistryObject<dev.xiaoye.doraemon.timecloth.TimeClothItem> TIME_CLOTH =
            ITEMS.register("time_cloth", dev.xiaoye.doraemon.timecloth.TimeClothItem::new);
    public static final RegistryObject<dev.xiaoye.doraemon.shockgun.ShockGunItem> SHOCK_GUN =
            ITEMS.register("shock_gun", dev.xiaoye.doraemon.shockgun.ShockGunItem::new);
    public static final RegistryObject<EntityType<AirProjectile>> AIR_PROJECTILE = WORLD_ENTITIES.register("air_projectile", () ->
            EntityType.Builder.<AirProjectile>of(AirProjectile::new, MobCategory.MISC)
                    .sized(AirCannonTuning.AIR_PROJECTILE_WIDTH, AirCannonTuning.AIR_PROJECTILE_WIDTH)
                    .clientTrackingRange(8).updateInterval(1).build("doraemon_gadgets:air_projectile"));
    public static final RegistryObject<ThroughRingItem> THROUGH_RING = ITEMS.register("through_ring", ThroughRingItem::new);
    public static final RegistryObject<EntityType<RingEndpoint>> RING_ENDPOINT = WORLD_ENTITIES.register("ring_endpoint", () ->
            EntityType.Builder.<RingEndpoint>of(RingEndpoint::new, MobCategory.MISC).sized(1F,1F).clientTrackingRange(8).updateInterval(20).build("doraemon_gadgets:ring_endpoint"));
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, DoraemonGadgets.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, DoraemonGadgets.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, DoraemonGadgets.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, DoraemonGadgets.MOD_ID);

    public static final RegistryObject<TakeCopterBlock> TAKE_COPTER_BLOCK = BLOCKS.register("take_copter", TakeCopterBlock::new);
    public static final RegistryObject<TakeCopterItem> TAKE_COPTER = ITEMS.register("take_copter", () -> new TakeCopterItem(TAKE_COPTER_BLOCK.get()));
    public static final RegistryObject<BlockEntityType<TakeCopterBlockEntity>> TAKE_COPTER_ENTITY = ENTITIES.register("take_copter", () ->
            BlockEntityType.Builder.of(TakeCopterBlockEntity::new, TAKE_COPTER_BLOCK.get()).build(null));
    public static final RegistryObject<AnywhereDoorBlock> ANYWHERE_DOOR_BLOCK = BLOCKS.register("anywhere_door", AnywhereDoorBlock::new);
    public static final RegistryObject<AnywhereDoorItem> ANYWHERE_DOOR = ITEMS.register("anywhere_door", () -> new AnywhereDoorItem(ANYWHERE_DOOR_BLOCK.get()));
    public static final RegistryObject<BlockEntityType<AnywhereDoorBlockEntity>> ANYWHERE_DOOR_ENTITY = ENTITIES.register("anywhere_door", () ->
            BlockEntityType.Builder.of(AnywhereDoorBlockEntity::new, ANYWHERE_DOOR_BLOCK.get()).build(null));
    public static final RegistryObject<BagItem> BAG = ITEMS.register("bag", BagItem::new);
    public static final RegistryObject<RetrievalBagItem> RETRIEVAL_BAG = ITEMS.register("retrieval_bag", RetrievalBagItem::new);
    public static final RegistryObject<OrchestraItem> ORCHESTRA = ITEMS.register("orchestra", OrchestraItem::new);
    public static final RegistryObject<EnlargingLightItem> ENLARGING_LIGHT = ITEMS.register("enlarging_light", EnlargingLightItem::new);
    public static final RegistryObject<ShrinkingLightItem> SHRINKING_LIGHT = ITEMS.register("shrinking_light", ShrinkingLightItem::new);
    public static final RegistryObject<StoneHatItem> STONE_HAT = ITEMS.register("stone_hat", StoneHatItem::new);
    public static final RegistryObject<AdaptationLightItem> ADAPTATION_LIGHT = ITEMS.register("adaptation_light", AdaptationLightItem::new);
    public static final RegistryObject<MomotaroDumplingItem> MOMOTARO_DUMPLING = ITEMS.register("momotaro_dumpling", MomotaroDumplingItem::new);
    public static final RegistryObject<GravityPaintItem> GRAVITY_PAINT = ITEMS.register("gravity_paint", GravityPaintItem::new);
    public static final RegistryObject<dev.xiaoye.doraemon.equipment.DoraemonArmorItem> DORAEMON_HOOD = ITEMS.register("doraemon_hood", () -> new dev.xiaoye.doraemon.equipment.DoraemonArmorItem(net.minecraft.world.item.ArmorItem.Type.HELMET));
    public static final RegistryObject<dev.xiaoye.doraemon.equipment.DoraemonArmorItem> DORAEMON_CHESTPLATE = ITEMS.register("doraemon_chestplate", () -> new dev.xiaoye.doraemon.equipment.DoraemonArmorItem(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
    public static final RegistryObject<dev.xiaoye.doraemon.equipment.DoraemonArmorItem> DORAEMON_LEGGINGS = ITEMS.register("doraemon_leggings", () -> new dev.xiaoye.doraemon.equipment.DoraemonArmorItem(net.minecraft.world.item.ArmorItem.Type.LEGGINGS));
    public static final RegistryObject<dev.xiaoye.doraemon.equipment.DoraemonArmorItem> DORAEMON_BOOTS = ITEMS.register("doraemon_boots", () -> new dev.xiaoye.doraemon.equipment.DoraemonArmorItem(net.minecraft.world.item.ArmorItem.Type.BOOTS));
    public static final RegistryObject<EntityType<MomotaroDumplingProjectile>> MOMOTARO_PROJECTILE = WORLD_ENTITIES.register("momotaro_dumpling", () ->
            EntityType.Builder.<MomotaroDumplingProjectile>of(MomotaroDumplingProjectile::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10).build("doraemon_gadgets:momotaro_dumpling"));
    public static final RegistryObject<EnvironmentalAdaptationEffect> ENVIRONMENTAL_ADAPTATION =
            EFFECTS.register("environmental_adaptation", EnvironmentalAdaptationEffect::new);
    public static final RegistryObject<dev.xiaoye.doraemon.shockgun.ShockEffect> SHOCK =
            EFFECTS.register("shock", dev.xiaoye.doraemon.shockgun.ShockEffect::new);
    // The visual trio is wider; the smaller hitbox lets vanilla pathfinding leave its starting node.
    public static final RegistryObject<EntityType<OrchestraEntity>> ORCHESTRA_ENTITY = WORLD_ENTITIES.register("orchestra", () ->
            EntityType.Builder.<OrchestraEntity>of(OrchestraEntity::new, MobCategory.CREATURE)
                    .sized(.72F, .5F).clientTrackingRange(10).updateInterval(2).build("doraemon_gadgets:orchestra"));
    public static final RegistryObject<MenuType<dev.xiaoye.doraemon.minidora.MiniDoraMenu>> MINI_DORA_MENU = MENUS.register("mini_dora", () -> IForgeMenuType.create(dev.xiaoye.doraemon.minidora.MiniDoraMenu::new));
    public static final RegistryObject<MenuType<BagMenu>> BAG_MENU = MENUS.register("bag", () ->
            IForgeMenuType.create(BagMenu::new));
    public static final RegistryObject<MenuType<dev.xiaoye.doraemon.gourmet.GourmetTableclothMenu>> GOURMET_TABLECLOTH_MENU = MENUS.register("gourmet_tablecloth", () ->
            IForgeMenuType.create(dev.xiaoye.doraemon.gourmet.GourmetTableclothMenu::new));
    public static final RegistryObject<MenuType<dev.xiaoye.doraemon.timecloth.TimeClothMenu>> TIME_CLOTH_MENU =
            MENUS.register("time_cloth", () -> IForgeMenuType.create(dev.xiaoye.doraemon.timecloth.TimeClothMenu::new));
    public static final RegistryObject<MenuType<dev.xiaoye.doraemon.retrieval.RetrievalBagMenu>> RETRIEVAL_BAG_MENU =
            MENUS.register("retrieval_bag", () -> IForgeMenuType.create(dev.xiaoye.doraemon.retrieval.RetrievalBagMenu::new));
    public static final RegistryObject<CreativeModeTab> GADGET_TAB = TABS.register("gadgets", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.doraemon_gadgets"))
            .icon(() -> TAKE_COPTER.get().getDefaultInstance())
            .displayItems((parameters, output) -> { output.accept(TAKE_COPTER.get()); output.accept(ANYWHERE_DOOR.get()); output.accept(THROUGH_RING.get()); output.accept(BAG.get()); output.accept(RETRIEVAL_BAG.get()); output.accept(AIR_CANNON.get()); output.accept(SHOCK_GUN.get()); output.accept(TIME_CLOTH.get()); output.accept(HIRARI_MANTLE.get()); output.accept(GOURMET_TABLECLOTH.get()); for(var color:net.minecraft.world.item.DyeColor.values()) output.accept(dev.xiaoye.doraemon.minidora.MiniDoraItem.colored(color)); output.accept(ORCHESTRA.get()); output.accept(ENLARGING_LIGHT.get()); output.accept(SHRINKING_LIGHT.get()); output.accept(STONE_HAT.get()); output.accept(ADAPTATION_LIGHT.get()); output.accept(MOMOTARO_DUMPLING.get()); output.accept(GRAVITY_PAINT.get()); output.accept(FUTURE_TECHNOLOGY_CORE.get()); output.accept(FUTURE_TECHNOLOGY_ENCYCLOPEDIA.get()); output.accept(DORAEMON_HOOD.get()); output.accept(DORAEMON_CHESTPLATE.get()); output.accept(DORAEMON_LEGGINGS.get()); output.accept(DORAEMON_BOOTS.get()); }).build());

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        RECIPES.register(bus);
        ENTITIES.register(bus);
        WORLD_ENTITIES.register(bus);
        MENUS.register(bus);
        EFFECTS.register(bus);
        TABS.register(bus);
    }
    private GadgetRegistry() {}
}
