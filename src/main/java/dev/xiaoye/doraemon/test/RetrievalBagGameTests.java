package dev.xiaoye.doraemon.test;

import com.mojang.authlib.GameProfile;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.retrieval.RetrievalAreas;
import dev.xiaoye.doraemon.retrieval.RetrievalBagData;
import dev.xiaoye.doraemon.retrieval.RetrievalBagItem;
import dev.xiaoye.doraemon.retrieval.RetrievalContainers;
import dev.xiaoye.doraemon.retrieval.RetrievalEntities;
import dev.xiaoye.doraemon.retrieval.RetrievalChunks;
import dev.xiaoye.doraemon.retrieval.RetrievalBagMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;

import java.util.List;
import java.util.UUID;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RetrievalBagGameTests {
    private static ServerPlayer player(GameTestHelper helper, BlockPos pos) {
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "retrieval-test")) {
            @Override public void displayClientMessage(Component message, boolean actionBar) {
                getPersistentData().putString("TestHint", message.getString());
            }
        };
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(helper.getLevel().getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
                    @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {
                        if (packet instanceof net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket payload
                                && payload.getIdentifier().getNamespace().equals(DoraemonGadgets.MOD_ID)) {
                            var buffer = new net.minecraft.network.FriendlyByteBuf(payload.getInternalData().duplicate());
                            if (buffer.readVarInt() == 20) {
                                CompoundTag snapshot = buffer.readNbt();
                                if (snapshot != null) player.getPersistentData().put("LastRetrievalSnapshot", snapshot);
                            }
                        }
                    }
                }, player);
        player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5);
        return player;
    }
    private static UUID heldBag(ServerPlayer player) {
        ItemStack stack = new ItemStack(dev.xiaoye.doraemon.registry.GadgetRegistry.RETRIEVAL_BAG.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return RetrievalBagItem.ensureId(stack);
    }
    private record MenuFixture(ServerPlayer player, UUID bag, ChestBlockEntity chest, RetrievalBagMenu menu, BlockPos pos) {}
    private static MenuFixture menuFixture(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        ChestBlockEntity chest = (ChestBlockEntity)h.getLevel().getBlockEntity(pos);
        ServerPlayer player = player(h, pos); UUID bag = heldBag(player);
        h.assertTrue(RetrievalContainers.bind(player, bag, pos, "容器测试"), "Fixture binding failed");

        return new MenuFixture(player, bag, chest, new RetrievalBagMenu(1, player.getInventory(), bag), pos);
    }
    private static int resourceSlot(RetrievalBagMenu menu, net.minecraft.world.item.Item item) {
        for (int i = 0; i < 54; i++) if (menu.getSlot(i).getItem().is(item)) return i;
        throw new IllegalStateException("Item absent from catalogue: " + item);
    }
    @GameTest(template = "empty") public static void unifiedMenuTakesHalfAndPlacesIntoPlayerInventory(GameTestHelper h) {
        MenuFixture f = menuFixture(h);
        try {
            f.chest.setItem(0, new ItemStack(Items.DIAMOND, 15)); f.menu.refresh(true);
            int slot = resourceSlot(f.menu, Items.DIAMOND);
            f.menu.clicked(slot, 1, ClickType.PICKUP, f.player);
            h.assertTrue(f.menu.getCarried().getCount() == 8 && f.chest.getItem(0).getCount() == 7, "Right click takes the larger half");
            f.menu.clicked(54, 1, ClickType.PICKUP, f.player);
            h.assertTrue(f.player.getInventory().items.get(9).getCount() == 1 && f.menu.getCarried().getCount() == 7, "Vanilla inventory placement takes one");
            f.menu.clicked(slot, 0, ClickType.PICKUP, f.player);
            h.assertTrue(f.menu.getCarried().getCount() == 14 && f.chest.getItem(0).isEmpty(), "Matching cursor must gather real remaining stock");
            f.menu.clicked(55, 0, ClickType.PICKUP, f.player);
            h.assertTrue(f.player.getInventory().items.get(10).getCount() == 14 && f.menu.getCarried().isEmpty(), "Cursor places into inventory normally");
            f.menu.setCarried(new ItemStack(Items.EMERALD, 3)); f.menu.clicked(slot, 0, ClickType.PICKUP, f.player);
            h.assertTrue(f.chest.getItem(0).isEmpty() && f.menu.getCarried().getCount() == 3, "Virtual slots never remotely insert stock");
            h.succeed();
        } finally { f.menu.removed(f.player); }
    }
    @GameTest(template = "empty") public static void unifiedMenuDragDistributesIntoPlayerSlots(GameTestHelper h) {
        MenuFixture f = menuFixture(h);
        try {
            f.chest.setItem(0, new ItemStack(Items.IRON_INGOT, 9)); f.menu.refresh(true);
            f.menu.clicked(resourceSlot(f.menu, Items.IRON_INGOT), 0, ClickType.PICKUP, f.player);
            f.menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, 0), ClickType.QUICK_CRAFT, f.player);
            for (int i = 54; i <= 56; i++) f.menu.clicked(i, AbstractContainerMenu.getQuickcraftMask(1, 0), ClickType.QUICK_CRAFT, f.player);
            f.menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, 0), ClickType.QUICK_CRAFT, f.player);
            h.assertTrue(f.menu.getCarried().isEmpty() && f.chest.getItem(0).isEmpty(), "Drag transfers the cursor once");
            for (int i = 9; i <= 11; i++) h.assertTrue(f.player.getInventory().items.get(i).getCount() == 3, "Drag division failed");
            h.succeed();
        } finally { f.menu.removed(f.player); }
    }
    @GameTest(template = "empty") public static void unifiedMenuShiftCapacityAndReplacementConserveStock(GameTestHelper h) {
        MenuFixture f = menuFixture(h);
        try {
            for (int i = 1; i < 36; i++) f.player.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
            f.player.getInventory().items.set(8, new ItemStack(Items.DIAMOND, 63));
            f.chest.setItem(0, new ItemStack(Items.DIAMOND, 32)); f.menu.refresh(true);
            int slot = resourceSlot(f.menu, Items.DIAMOND);
            f.menu.clicked(slot, 0, ClickType.QUICK_MOVE, f.player);
            h.assertTrue(f.chest.getItem(0).getCount() == 31 && f.player.getInventory().countItem(Items.DIAMOND) == 64, "Shift moves only capacity");
            f.menu.clicked(slot, 0, ClickType.QUICK_MOVE, f.player);
            h.assertTrue(f.chest.getItem(0).getCount() == 31, "Full inventory preserves stock");
            f.player.getInventory().items.set(8, ItemStack.EMPTY); f.chest.setItem(0, new ItemStack(Items.DIAMOND, 2));
            f.menu.clicked(slot, 0, ClickType.PICKUP, f.player);
            h.assertTrue(f.menu.getCarried().getCount() == 2, "Click rereads live stock");
            h.getLevel().destroyBlock(f.pos, false); h.getLevel().setBlockAndUpdate(f.pos, Blocks.CHEST.defaultBlockState());
            var replacement = (ChestBlockEntity)h.getLevel().getBlockEntity(f.pos); replacement.setItem(0, new ItemStack(Items.DIAMOND, 64));
            f.menu.clicked(slot, 0, ClickType.PICKUP, f.player);
            h.assertTrue(replacement.getItem(0).getCount() == 64 && f.menu.getCarried().getCount() == 2, "Replacement identity is rejected");
            f.menu.removed(f.player);
            h.assertTrue(f.player.getInventory().countItem(Items.DIAMOND) == 2 && f.menu.getCarried().isEmpty(), "Closing returns the cursor"); h.succeed();
        } finally { f.menu.removed(f.player); }
    }
    @GameTest(template = "empty") public static void animalStoragePreservesNbtAndRejectsUnsafeRelease(GameTestHelper h) {
        h.killAllEntities();
        BlockPos ground = h.absolutePos(new BlockPos(2, 1, 2));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            h.getLevel().setBlockAndUpdate(ground.offset(x, 0, z), Blocks.STONE.defaultBlockState());
            for (int y = 1; y <= 3; y++) h.getLevel().setBlockAndUpdate(ground.offset(x, y, z), Blocks.AIR.defaultBlockState());
        }
        ServerPlayer player = player(h, ground.offset(-2, 0, -2)); UUID bag = heldBag(player);
        var wolf = EntityType.WOLF.create(h.getLevel());
        wolf.setPos(ground.getX() + .5, ground.getY() + 1, ground.getZ() + .5);
        wolf.setTame(true); wolf.setOwnerUUID(player.getUUID()); wolf.setAge(-1800);
        wolf.setCustomName(Component.literal("小白")); wolf.setCollarColor(net.minecraft.world.item.DyeColor.MAGENTA);
        wolf.setHealth(9); wolf.setNoAi(true);
        wolf.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND, 2));
        h.getLevel().addFreshEntity(wolf); UUID entityId = wolf.getUUID();
        h.assertTrue(RetrievalEntities.capture(player, bag, wolf), "Wolf capture failed");
        var data = RetrievalBagData.get(player.server); var binding = data.bag(bag).entities.get(0);
        h.assertTrue(wolf.isRemoved() && binding.stored(), "Captured wolf must exist only in bag data");
        var disk = RetrievalBagData.load(data.save(new CompoundTag())).bag(bag).entities.get(0);
        h.assertTrue(disk.stored() && disk.entityId.equals(entityId) && !binding.summary().contains("StoredEntity"), "Stored NBT must survive saving and remain server-side");
        h.getLevel().setBlockAndUpdate(ground.above(), Blocks.STONE.defaultBlockState());
        h.assertTrue(!RetrievalEntities.release(player, bag, binding, ground, Direction.UP) && binding.stored(), "A blocked release must preserve the stored animal");
        h.getLevel().setBlockAndUpdate(ground.above(), Blocks.AIR.defaultBlockState());
        var diagnostic = EntityType.loadEntityRecursive(binding.storedEntity.copy(), h.getLevel(), e -> e);
        diagnostic.refreshDimensions(); diagnostic.moveTo(ground.getX() + .5, ground.getY() + 1, ground.getZ() + .5, 0, 0);
        h.assertTrue(RetrievalEntities.release(player, bag, binding, ground, Direction.UP),
                "Safe release failed: " + player.getPersistentData().getString("TestHint") + "; box=" + diagnostic.getBoundingBox()
                + "; collision=" + h.getLevel().noCollision(diagnostic, diagnostic.getBoundingBox())
                + "; entities=" + h.getLevel().getEntities(diagnostic, diagnostic.getBoundingBox())
                + "; player=" + player.getBoundingBox());
        var restored = (net.minecraft.world.entity.animal.Wolf)h.getLevel().getEntity(entityId);
        h.assertTrue(restored != null && restored.isTame() && player.getUUID().equals(restored.getOwnerUUID())
                && restored.getAge() == -1800 && restored.getHealth() == 9 && restored.getCollarColor() == net.minecraft.world.item.DyeColor.MAGENTA
                && restored.getCustomName().getString().equals("小白") && restored.getMainHandItem().getCount() == 2 && restored.isNoAi(),
                "Wolf name, health, age, owner, color, equipment or AI state was lost");
        h.assertTrue(!binding.stored() && !RetrievalEntities.release(player, bag, binding, ground, Direction.UP), "A second release must not duplicate the wolf");
        restored.discard(); h.succeed();
    }
    @GameTest(template = "empty") public static void catalogueScrollKeepsCursorAndRejectsStaleClicks(GameTestHelper h) {
        MenuFixture f = menuFixture(h);
        try {
            for (int i = 0; i < 27; i++) {
                ItemStack stack = new ItemStack(Items.DIAMOND, 2); stack.getOrCreateTag().putInt("Variant", i); f.chest.setItem(i, stack);
            }
            for (int c = 1; c <= 2; c++) {
                BlockPos pos = f.pos.offset(c == 1 ? 2 : 0, 0, c == 2 ? 2 : 0);
                h.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
                h.assertTrue(RetrievalContainers.bind(f.player, f.bag, pos, "分页箱" + c), "Scroll source binding failed");
                var chest = (ChestBlockEntity)h.getLevel().getBlockEntity(pos);
                for (int i = 0; i < 27; i++) {
                    ItemStack stack = new ItemStack(Items.DIAMOND, 2); stack.getOrCreateTag().putInt("Variant", c * 27 + i); chest.setItem(i, stack);
                }
            }
            f.menu.refresh(true); int old = f.menu.revision();
            h.assertTrue(f.menu.pageCount() == 4, "81 distinct identities must scroll beyond 54 visible slots");
            f.menu.filter(null, "emerald"); f.menu.clickResource(old, 0, 0, false);
            h.assertTrue(f.menu.getCarried().isEmpty() && f.chest.getItem(0).getCount() == 2, "Stale catalogue clicks cannot retarget");
            f.menu.filter(null, ""); f.menu.clicked(0, 0, ClickType.PICKUP, f.player);
            h.assertTrue(f.menu.getCarried().getCount() == 2, "NBT-distinct stack extraction failed");
            ItemStack cursor = f.menu.getCarried().copy(); f.menu.clickMenuButton(f.player, 1);
            h.assertTrue(f.menu.page() == 1 && ItemStack.matches(cursor, f.menu.getCarried()), "Scrolling must preserve cursor identity"); h.succeed();
        } finally { f.menu.removed(f.player); }
    }
    @GameTest(template = "empty") public static void ordinaryAnimalTypesStoreAndRestoreWithoutEggs(GameTestHelper h) {
        h.killAllEntities();
        BlockPos ground = h.absolutePos(new BlockPos(2, 1, 2));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            h.getLevel().setBlockAndUpdate(ground.offset(x, 0, z), Blocks.STONE.defaultBlockState());
            for (int y = 1; y <= 4; y++) h.getLevel().setBlockAndUpdate(ground.offset(x, y, z), Blocks.AIR.defaultBlockState());
        }
        ServerPlayer player = player(h, ground.offset(-2, 0, -2)); UUID bag = heldBag(player);
        for (EntityType<?> type : new EntityType<?>[]{EntityType.COW, EntityType.SHEEP, EntityType.PIG, EntityType.CHICKEN,
                EntityType.CAT, EntityType.HORSE, EntityType.RABBIT, EntityType.FOX}) {
            var animal = (net.minecraft.world.entity.LivingEntity)type.create(h.getLevel());
            if (animal instanceof net.minecraft.world.entity.animal.Sheep sheep) {
                sheep.setColor(net.minecraft.world.item.DyeColor.BLUE); sheep.setSheared(true);
            }
            animal.setPos(ground.getX() + .5, ground.getY() + 1, ground.getZ() + .5); h.getLevel().addFreshEntity(animal);
            h.assertTrue(RetrievalEntities.capture(player, bag, animal), "Could not store " + type);
            var bindings = RetrievalBagData.get(player.server).bag(bag).entities;
            var binding = bindings.get(bindings.size() - 1);
            h.assertTrue(RetrievalEntities.release(player, bag, binding, ground, Direction.UP), "Could not release " + type);
            var restored = h.getLevel().getEntity(animal.getUUID());
            h.assertTrue(restored != null && restored.getType() == type, "Restored wrong type for " + type);
            if (restored instanceof net.minecraft.world.entity.animal.Sheep sheep)
                h.assertTrue(sheep.getColor() == net.minecraft.world.item.DyeColor.BLUE && sheep.isSheared(), "Sheep variant/sheared state lost");
            restored.discard();
        }
        h.assertTrue(!RetrievalEntities.canStore(player) && !RetrievalEntities.canStore(EntityType.WITHER.create(h.getLevel()))
                && !RetrievalEntities.canStore(EntityType.ENDER_DRAGON.create(h.getLevel()))
                && !RetrievalEntities.canStore(EntityType.WARDEN.create(h.getLevel())), "Player or special boss entity allowed");
        h.succeed();
    }
    @GameTest(template = "empty") public static void bagDataSurvivesSaveAndIsIsolated(GameTestHelper helper) {
        ItemStack first = new ItemStack(dev.xiaoye.doraemon.registry.GadgetRegistry.RETRIEVAL_BAG.get());
        ItemStack second = first.copy();
        UUID id = RetrievalBagItem.ensureId(first);
        helper.assertTrue(id.equals(RetrievalBagItem.id(first)) && RetrievalBagItem.id(second) == null,
                "An uninitialized stack received another bag's identity");
        helper.assertTrue(!id.equals(RetrievalBagItem.ensureId(second)), "Independent bags share a UUID");
        RetrievalBagData data = new RetrievalBagData();
        data.bag(id).areas.add(new RetrievalBagData.AreaBinding(UUID.randomUUID(), "河边水源",
                ResourceLocation.tryParse("minecraft:overworld"), new BlockPos(1, 2, 3), new BlockPos(5, 4, 7)));
        data.bag(id).selectedArea = data.bag(id).areas.get(0).id;
        data.bag(id).selectedFluid = "minecraft:water";
        RetrievalBagData restored = RetrievalBagData.load(data.save(new CompoundTag()));
        helper.assertTrue(restored.findBag(id).areas.get(0).name.equals("河边水源")
                && restored.findBag(id).selectedArea.equals(data.bag(id).selectedArea)
                && restored.findBag(id).selectedFluid.equals("minecraft:water"), "Bag data did not survive NBT round trip");
        helper.assertTrue(restored.findBag(RetrievalBagItem.id(second)) == null, "Independent bag leaked another bag's data");
        helper.succeed();
    }
    @GameTest(template = "empty") public static void containerMovesRealItemsAndReplacementInvalidates(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        ChestBlockEntity chest = (ChestBlockEntity)helper.getLevel().getBlockEntity(pos);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 32));
        ServerPlayer player = player(helper, pos);
        UUID bag = UUID.randomUUID();
        helper.assertTrue(RetrievalContainers.bind(player, bag, pos, "主仓库"), "Chest binding failed");
        var binding = RetrievalBagData.get(helper.getLevel().getServer()).bag(bag).containers.get(0);
        helper.assertTrue(RetrievalContainers.contents(player, List.of(binding)).stream().anyMatch(e -> e.item.is(Items.DIAMOND) && e.count == 32),
                "Stored diamonds were not aggregated");
        helper.assertTrue(RetrievalContainers.retrieve(player, List.of(binding), new ItemStack(Items.DIAMOND), 1) == 1,
                "Single-item extraction failed");
        helper.assertTrue(chest.getItem(0).getCount() == 31 && player.getInventory().countItem(Items.DIAMOND) == 1,
                "Extraction did not conserve items");
        helper.getLevel().destroyBlock(pos, false);
        helper.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity)helper.getLevel().getBlockEntity(pos)).setItem(0, new ItemStack(Items.DIAMOND, 64));
        helper.assertTrue(!RetrievalContainers.valid(player, binding), "Replacement chest inherited the old identity");
        helper.assertTrue(RetrievalContainers.retrieve(player, List.of(binding), new ItemStack(Items.DIAMOND), 0) == 0,
                "An invalid binding extracted from the replacement chest");
        helper.succeed();
    }
    @GameTest(template = "empty") public static void areaBoundsAndCapacityPreserveBlocks(GameTestHelper helper) {
        helper.assertTrue(RetrievalAreas.validSize(BlockPos.ZERO, new BlockPos(7, 7, 7)), "8x8x8 rejected");
        helper.assertTrue(!RetrievalAreas.validSize(BlockPos.ZERO, new BlockPos(8, 7, 7)), "9x8x8 accepted");
        helper.assertTrue(RetrievalAreas.validSize(BlockPos.ZERO, new BlockPos(4, 2, 6)), "5x3x7 rejected");
        BlockPos first = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos second = helper.absolutePos(new BlockPos(2, 1, 1));
        helper.getLevel().setBlockAndUpdate(first, Blocks.SAND.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(second, Blocks.SAND.defaultBlockState());
        ServerPlayer player = player(helper, first);
        for (int i = 0; i < 35; i++) player.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
        player.getInventory().items.set(35, new ItemStack(Items.SAND, 63));
        var area = new RetrievalBagData.AreaBinding(UUID.randomUUID(), "沙漠", helper.getLevel().dimension().location(), first, second);
        int moved = RetrievalAreas.retrieveBlocks(player, area, ResourceLocation.tryParse("minecraft:sand"), 0);
        helper.assertTrue(moved == 1 && player.getInventory().countItem(Items.SAND) == 64,
                "The full inventory did not limit extraction to one block");
        helper.assertTrue((helper.getLevel().getBlockState(first).is(Blocks.SAND) ? 1 : 0)
                + (helper.getLevel().getBlockState(second).is(Blocks.SAND) ? 1 : 0) == 1,
                "Area extraction removed more blocks than delivered");
        helper.succeed();
    }
    @GameTest(template = "empty") public static void onlySourceFluidMovesWithoutBuckets(GameTestHelper helper) {
        helper.assertTrue(RetrievalAreas.source(Fluids.WATER.getSource(false)).equals("minecraft:water"), "Water source rejected");
        helper.assertTrue(RetrievalAreas.source(Fluids.FLOWING_WATER.getFlowing(4, false)).isEmpty(), "Flowing water counted as source");
        BlockPos source = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos clicked = helper.absolutePos(new BlockPos(3, 1, 1));
        helper.getLevel().setBlockAndUpdate(source, Blocks.WATER.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(clicked, Blocks.STONE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(clicked.below(), Blocks.STONE.defaultBlockState());
        ServerPlayer player = player(helper, clicked);
        var area = new RetrievalBagData.AreaBinding(UUID.randomUUID(), "水源", helper.getLevel().dimension().location(), source, source);
        helper.assertTrue(RetrievalAreas.scan(player, area).fluids.getOrDefault("minecraft:water", 0) == 1,
                "The source was not counted once");
        helper.assertTrue(!RetrievalAreas.moveFluid(player, area, "minecraft:water", clicked, Direction.DOWN)
                && helper.getLevel().getFluidState(source).isSource(), "Invalid placement consumed the source");
        helper.assertTrue(RetrievalAreas.moveFluid(player, area, "minecraft:water", clicked, Direction.UP), "Fluid move failed");
        helper.assertTrue(!helper.getLevel().getFluidState(source).isSource()
                && helper.getLevel().getFluidState(clicked.above()).isSource(), "Fluid was not truly moved");
        helper.assertTrue(player.getInventory().countItem(Items.WATER_BUCKET) == 0
                && player.getInventory().countItem(Items.BUCKET) == 0, "Fluid move created a bucket");
        helper.succeed();
    }
    @GameTest(template = "empty") public static void allStorageExtractsAcrossSourcesWithoutDuplication(GameTestHelper helper) {
        ServerPlayer player = player(helper, helper.absolutePos(new BlockPos(1, 1, 1)));
        UUID bag = UUID.randomUUID();
        int[] amounts = {32, 48, 12};
        BlockPos[] positions = {new BlockPos(1, 1, 1), new BlockPos(3, 1, 1), new BlockPos(1, 1, 3)};
        for (int i = 0; i < amounts.length; i++) {
            BlockPos pos = helper.absolutePos(positions[i]);
            helper.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
            ((ChestBlockEntity)helper.getLevel().getBlockEntity(pos)).setItem(0, new ItemStack(Items.IRON_INGOT, amounts[i]));
            helper.assertTrue(RetrievalContainers.bind(player, bag, pos, "仓库" + i), "Could not bind source " + i);
        }
        List<RetrievalBagData.ContainerBinding> bindings = RetrievalBagData.get(helper.getLevel().getServer()).bag(bag).containers;
        helper.assertTrue(RetrievalContainers.contents(player, bindings).stream()
                .anyMatch(e -> e.item.is(Items.IRON_INGOT) && e.count == 92 && e.sources.size() == 3),
                "All storage did not combine identical stacks across containers");
        int taken = RetrievalContainers.retrieve(player, bindings, new ItemStack(Items.IRON_INGOT), 0);
        int remaining = 0;
        for (BlockPos relative : positions)
            remaining += ((ChestBlockEntity)helper.getLevel().getBlockEntity(helper.absolutePos(relative)))
                    .getItem(0).getCount();
        helper.assertTrue(taken == 64 && remaining == 28 && player.getInventory().countItem(Items.IRON_INGOT) == 64,
                "All-storage extraction did not conserve 92 ingots");
        helper.succeed();
    }
    @GameTest(template = "empty") public static void boundMobDespawnAndDeathStatus(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        Cow cow = EntityType.COW.create(helper.getLevel());
        cow.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        helper.assertTrue(helper.getLevel().addFreshEntity(cow), "Cow did not spawn");
        ServerPlayer player = player(helper, pos); UUID bagId = UUID.randomUUID();
        helper.assertTrue(RetrievalEntities.bind(player, bagId, cow), "Cow binding failed");
        helper.assertTrue(!RetrievalEntities.bind(player, UUID.randomUUID(), cow), "A second bag controlled the same cow");
        MobSpawnEvent.AllowDespawn attempt = new MobSpawnEvent.AllowDespawn(cow, helper.getLevel());
        RetrievalEntities.allowDespawn(attempt);
        helper.assertTrue(attempt.getResult() == Event.Result.DENY, "Bound cow may naturally despawn");
        var data = RetrievalBagData.get(helper.getLevel().getServer());
        var binding = data.bag(bagId).entities.get(0);
        helper.assertTrue(RetrievalEntities.status(player, binding).equals("NORMAL"), "Loaded cow was not normal");
        RetrievalEntities.death(new LivingDeathEvent(cow, helper.getLevel().damageSources().generic()));
        helper.assertTrue(RetrievalEntities.status(player, binding).equals("DEAD"), "Death event was not recorded");
        data.bag(bagId).entities.remove(binding);
        RetrievalEntities.unbind(player, binding);
        MobSpawnEvent.AllowDespawn after = new MobSpawnEvent.AllowDespawn(cow, helper.getLevel());
        RetrievalEntities.allowDespawn(after);
        helper.assertTrue(after.getResult() == Event.Result.DEFAULT, "Unbound cow remained protected from despawn");
        helper.succeed();
    }
    @GameTest(template = "empty") public static void doubleChestIsOneBinding(GameTestHelper helper) {
        BlockPos left = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos right = helper.absolutePos(new BlockPos(2, 1, 1));
        helper.getLevel().setBlockAndUpdate(left, Blocks.CHEST.defaultBlockState()
                .setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT));
        helper.getLevel().setBlockAndUpdate(right, Blocks.CHEST.defaultBlockState()
                .setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT));
        ((ChestBlockEntity)helper.getLevel().getBlockEntity(left)).setItem(0, new ItemStack(Items.EMERALD, 7));
        ((ChestBlockEntity)helper.getLevel().getBlockEntity(right)).setItem(0, new ItemStack(Items.EMERALD, 12));
        ServerPlayer player = player(helper, left); UUID bag = UUID.randomUUID();
        helper.assertTrue(RetrievalContainers.bind(player, bag, left, "大箱子"), "Double chest first binding failed");
        var bindings = RetrievalBagData.get(helper.getLevel().getServer()).bag(bag).containers;
        helper.assertTrue(!RetrievalContainers.bind(player, bag, right, "重复") && bindings.size() == 1,
                "The other chest half created a duplicate binding");
        helper.assertTrue(RetrievalContainers.contents(player, bindings).stream().anyMatch(e -> e.item.is(Items.EMERALD) && e.count == 19),
                "The double chest was not read as one inventory");
        helper.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 200) public static void crossDimensionRecallKeepsCowDataAndBinding(GameTestHelper helper) {
        crossDimensionRecall(helper, new BlockPos(0, 95, 0), 0);
    }
    @GameTest(template = "empty", timeoutTicks = 200) public static void crossDimensionRecallWaitsPastOriginalDeadline(GameTestHelper helper) {
        crossDimensionRecall(helper, new BlockPos(64, 95, 64), 120);
    }
    private static void crossDimensionRecall(GameTestHelper helper, BlockPos platform, int readyAfterTick) {
        BlockPos sourcePos = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlockAndUpdate(sourcePos.below(), Blocks.STONE.defaultBlockState());
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            for (int y = 0; y <= 2; y++) helper.getLevel().setBlockAndUpdate(sourcePos.offset(x, y, z), Blocks.AIR.defaultBlockState());
        Cow cow = EntityType.COW.create(helper.getLevel());
        cow.setPos(sourcePos.getX() + .5, sourcePos.getY(), sourcePos.getZ() + .5);
        cow.setHealth(9); cow.setCustomName(net.minecraft.network.chat.Component.literal("旺财")); cow.setNoAi(true);
        helper.assertTrue(helper.getLevel().addFreshEntity(cow), "Cow did not spawn");
        UUID entityId = cow.getUUID(); UUID bagId = UUID.randomUUID();
        helper.assertTrue(RetrievalEntities.bind(player(helper, sourcePos), bagId, cow), "Cow binding failed");
        var nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            nether.setBlockAndUpdate(platform.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            for (int y = 0; y <= 4; y++) nether.setBlockAndUpdate(platform.offset(x, y, z), Blocks.AIR.defaultBlockState());
        }
        RetrievalChunks destinationTicket = new RetrievalChunks(nether, platform, platform);
        String[] hint = {""};
        ServerPlayer destination = new ServerPlayer(helper.getLevel().getServer(), nether,
                new GameProfile(UUID.randomUUID(), "nether-retrieval")) {
            @Override public void displayClientMessage(net.minecraft.network.chat.Component message, boolean actionBar) {
                hint[0] = message.getString();
            }
        };
        destination.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(
                helper.getLevel().getServer(), new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
                    @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
                }, destination);
        destination.setPos(platform.getX() + .5, platform.getY(), platform.getZ() + .5);
        nether.addNewPlayer(destination);
        var binding = RetrievalBagData.get(helper.getLevel().getServer()).bag(bagId).entities.get(0);
        helper.runAtTickTime(199, () -> {
            nether.removePlayerImmediately(destination, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            destinationTicket.close();
            helper.fail("Destination entity chunk did not load before the test deadline");
        });
        helper.startSequence().thenWaitUntil(() -> {
            destinationTicket.keepAlive();
            // The late-readiness case exceeds both the old deadline and ticket expiry.
            helper.assertTrue(helper.getTick() >= readyAfterTick && destinationTicket.entitiesReady(),
                    "Waiting for destination entity chunk at tick " + helper.getTick());
        }).thenExecute(() -> RetrievalEntities.retrieve(destination, bagId, binding)).thenWaitUntil(() -> {
            destinationTicket.keepAlive();
            // A successful native transfer can still be queued behind asynchronous entity-section loading.
            helper.assertTrue(nether.getEntity(binding.entityId) instanceof Cow, "Waiting for transferred cow entity section");
        }).thenExecute(() -> {
            try {
                Cow moved = nether.getEntity(binding.entityId) instanceof Cow found ? found : null;
                helper.assertTrue(moved != null && helper.getLevel().getEntity(entityId) == null,
                        "Cross-dimension recall did not replace the source exactly once: hint=" + hint[0]
                                + ", destination=" + (moved != null) + ", source=" + (helper.getLevel().getEntity(entityId) != null)
                                + ", recorded=" + binding.dimension + ", originalId=" + entityId
                                + ", bindingId=" + binding.entityId + ", nearby=" + nether.getEntitiesOfClass(Cow.class,
                                new AABB(platform).inflate(15)).stream().map(e -> e.getUUID().toString()).toList());
                helper.assertTrue(moved.getHealth() == 9 && moved.isNoAi() && moved.getCustomName().getString().equals("旺财")
                        && binding.dimension.equals(Level.NETHER.location())
                        && moved.getPersistentData().getUUID(RetrievalBagData.ENTITY_BINDING_ID).equals(binding.id),
                        "Cow data or binding identity was lost: health=" + moved.getHealth()
                                + " noAI=" + moved.isNoAi() + " name=" + moved.getCustomName()
                                + " dimension=" + binding.dimension + " savedId="
                                + moved.getPersistentData().getUUID(RetrievalBagData.ENTITY_BINDING_ID) + " expectedId=" + binding.id);
            } finally {
                nether.removePlayerImmediately(destination, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                destinationTicket.close();
            }
        }).thenSucceed();
    }
    @GameTest(template = "empty") public static void unifiedSourcesDeduplicateOverlapAndTakeInPriorityOrder(GameTestHelper h) {
        MenuFixture f = menuFixture(h); var saved = RetrievalBagData.get(f.player.server).bag(f.bag);
        BlockPos second = f.pos.offset(2, 0, 0), block = f.pos.offset(0, 0, 2);
        h.getLevel().setBlockAndUpdate(second, Blocks.CHEST.defaultBlockState());
        var other = (ChestBlockEntity)h.getLevel().getBlockEntity(second);
        f.chest.setItem(0, new ItemStack(Items.STONE, 20)); other.setItem(0, new ItemStack(Items.STONE, 50));
        h.assertTrue(RetrievalContainers.bind(f.player, f.bag, second, "第二箱"), "Second binding failed");
        h.getLevel().setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
        var a = new RetrievalBagData.AreaBinding(UUID.randomUUID(), "区域 A", h.getLevel().dimension().location(), block, block);
        var b = new RetrievalBagData.AreaBinding(UUID.randomUUID(), "区域 B", a.dimension, block, block);
        saved.areas.add(a); saved.areas.add(b); saved.containers.add(saved.containers.get(0));
        var drop = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), block.getX() + .5, block.getY() + .5, block.getZ() + .5, new ItemStack(Items.STONE, 10));
        drop.setNoPickUpDelay(); h.getLevel().addFreshEntity(drop);
        try {
            f.menu.refresh(true); int slot = resourceSlot(f.menu, Items.STONE);
            h.assertTrue(f.menu.view().getList("Entries", 10).getCompound(slot).getLong("Count") == 81, "Duplicates and overlaps must count only once");
            f.menu.clicked(slot, 0, ClickType.PICKUP, f.player);
            h.assertTrue(f.menu.getCarried().getCount() == 64 && f.chest.getItem(0).isEmpty() && other.getItem(0).getCount() == 6
                    && drop.getItem().getCount() == 10 && h.getLevel().getBlockState(block).is(Blocks.STONE), "Containers must take priority across sources");
            f.menu.clicked(54, 0, ClickType.PICKUP, f.player);
            f.menu.clicked(slot, 0, ClickType.QUICK_MOVE, f.player);
            h.assertTrue(f.player.getInventory().countItem(Items.STONE) == 81 && drop.isRemoved() && h.getLevel().getBlockState(block).isAir(), "Shift must conserve all source stock");
            h.getLevel().setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
            f.menu.filter(b.id, "stone");
            h.assertTrue(f.menu.view().getList("Entries", 10).getCompound(0).getLong("Count") == 1, "Filtering either overlapping area must show its own live resource");
            h.succeed();
        } finally { drop.discard(); f.menu.removed(f.player); }
    }
    @GameTest(template = "empty") public static void nbtIdentityAndTwoMenusCompeteWithoutCopies(GameTestHelper h) {
        MenuFixture f = menuFixture(h);
        ItemStack named = new ItemStack(Items.DIAMOND, 4); named.setHoverName(Component.literal("特殊钻石"));
        f.chest.setItem(0, new ItemStack(Items.DIAMOND, 20)); f.chest.setItem(1, named);
        f.menu.refresh(true);
        ServerPlayer second = player(h, f.pos); second.setItemInHand(InteractionHand.MAIN_HAND, f.player.getMainHandItem().copy());
        var menu = new RetrievalBagMenu(2, second.getInventory(), f.bag);
        try {
            h.assertTrue(f.menu.view().getList("Entries", 10).getCompound(1).getLong("Count") == 4, "Distinct item NBT must never aggregate");
            f.menu.clicked(0, 0, ClickType.PICKUP, f.player); menu.clicked(0, 0, ClickType.PICKUP, second);
            h.assertTrue(f.menu.getCarried().getCount() == 20 && menu.getCarried().isEmpty() && f.chest.getItem(1).getCount() == 4, "A competing stale menu must not take another identity or copy stock");
            f.menu.clicked(54, 0, ClickType.PICKUP, f.player); f.menu.clicked(0, 0, ClickType.PICKUP, f.player);
            h.assertTrue(f.menu.getCarried().hasCustomHoverName() && f.menu.getCarried().getCount() == 4, "NBT is preserved on extraction"); h.succeed();
        } finally { f.menu.removed(f.player); menu.removed(second); }
    }
    @GameTest(template = "empty") public static void indivisibleBlocksAndCancelledBreakPreserveWorld(GameTestHelper h) {
        MenuFixture f = menuFixture(h); BlockPos block = f.pos.offset(2, 0, 0);
        h.getLevel().setBlockAndUpdate(block, Blocks.STONE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
        var area = new RetrievalBagData.AreaBinding(UUID.randomUUID(), "台阶", h.getLevel().dimension().location(), block, block);
        RetrievalBagData.get(f.player.server).bag(f.bag).areas.add(area); f.menu.refresh(true);
        try {
            int slot = resourceSlot(f.menu, Items.STONE_SLAB);
            f.menu.setCarried(new ItemStack(Items.STONE_SLAB, 63)); f.menu.clicked(slot, 0, ClickType.PICKUP, f.player);
            h.assertTrue(f.menu.getCarried().getCount() == 63 && h.getLevel().getBlockState(block).is(Blocks.STONE_SLAB), "An indivisible two-item block cannot fill one free space");
            f.menu.setCarried(ItemStack.EMPTY);
            java.util.function.Consumer<net.minecraftforge.event.level.BlockEvent.BreakEvent> deny = event -> { if (event.getPos().equals(block)) event.setCanceled(true); };
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(deny);
            try { f.menu.clicked(slot, 0, ClickType.PICKUP, f.player); h.assertTrue(f.menu.getCarried().isEmpty() && h.getLevel().getBlockState(block).is(Blocks.STONE_SLAB), "Cancelled break must preserve both world and cursor"); }
            finally { net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(deny); }
            f.menu.clicked(slot, 0, ClickType.PICKUP, f.player);
            h.assertTrue(f.menu.getCarried().getCount() == 2 && h.getLevel().getBlockState(block).isAir(), "Successful extraction must transfer the entire block quantity"); h.succeed();
        } finally { f.menu.removed(f.player); }
    }
    @GameTest(template = "empty") public static void boundLivingMobAndAliasSurviveSaveAndUnsafeRecall(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1)); ServerPlayer p = player(h, pos); UUID bag = heldBag(p);
        Cow cow = EntityType.COW.create(h.getLevel()); cow.setNoAi(true); cow.setCustomName(Component.literal("世界名字")); cow.setPos(p.position()); h.getLevel().addFreshEntity(cow);
        h.assertTrue(RetrievalEntities.bindHeld(p, bag, cow) && !cow.isRemoved(), "Binding must leave the original living entity in the world");
        var data = RetrievalBagData.get(p.server); var binding = data.bag(bag).entities.get(0);
        binding.name = "皮包别名"; binding.renamed = true; data.bag(bag).selectedEntity = binding.id;
        RetrievalEntities.livingTick(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(cow));
        h.assertTrue(binding.name.equals("皮包别名") && cow.getCustomName().getString().equals("世界名字"), "Bag alias must not overwrite or follow world name");
        var disk = RetrievalBagData.load(data.save(new CompoundTag())).bag(bag);
        h.assertTrue(disk.entities.get(0).renamed && disk.entities.get(0).name.equals("皮包别名") && disk.selectedEntity.equals(binding.id), "Alias and selected UUID must survive reload");
        BlockPos target = pos.offset(2, 0, 2);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = -2; y <= 4; y++) h.getLevel().setBlockAndUpdate(target.offset(x, y, z), Blocks.STONE.defaultBlockState());
        var before = cow.position(); RetrievalEntities.retrieveAt(p, bag, binding, target, Direction.UP);
        h.assertTrue(cow.position().equals(before) && data.bag(bag).selectedEntity.equals(binding.id), "Unsafe recall must preserve entity and pending selection");
        cow.discard(); h.succeed();
    }
    private static CompoundTag request(ServerPlayer player, String action, int sequence) {
        CompoundTag snapshot = player.getPersistentData().getCompound("LastRetrievalSnapshot");
        CompoundTag tag = new CompoundTag(); tag.putUUID("Session", snapshot.getUUID("Session"));
        tag.putInt("Menu", snapshot.getInt("Menu")); tag.putLong("RequestId", sequence); tag.putString("Action", action); return tag;
    }
    @GameTest(template = "empty") public static void guiRequestsRenameFilterUnbindAndKeepWorldContents(GameTestHelper h) {
        MenuFixture f = menuFixture(h); f.menu.removed(f.player); f.chest.setItem(0, new ItemStack(Items.STONE, 35)); f.chest.setItem(1, new ItemStack(Items.STONE, 35));
        var data = RetrievalBagData.get(f.player.server); var bag = data.bag(f.bag); var binding = bag.containers.get(0);
        try {
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.open(f.player, InteractionHand.MAIN_HAND);
            h.assertTrue(f.player.containerMenu instanceof RetrievalBagMenu, "Opening must directly create the unified menu");
            var menu = (RetrievalBagMenu)f.player.containerMenu;
            h.assertTrue(f.player.getPersistentData().getCompound("LastRetrievalSnapshot").getList("Entries", 10).getCompound(0).getLong("Count") == 70, "Opening snapshot must include real stock");
            CompoundTag rename = request(f.player, "RENAME", 1); rename.putUUID("Id", binding.id); rename.putString("Name", "新仓库");
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.request(f.player, rename);
            h.assertTrue(binding.name.equals("新仓库") && f.chest.getItem(0).getCount() + f.chest.getItem(1).getCount() == 70, "Rename only changes the binding alias");
            CompoundTag filter = request(f.player, "FILTER", 2); filter.putUUID("Id", binding.id); filter.putString("Query", "石头");
            var matches = new net.minecraft.nbt.ListTag(); matches.add(net.minecraft.nbt.StringTag.valueOf("minecraft:stone")); filter.put("Matches", matches);
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.request(f.player, filter);
            h.assertTrue(menu.getSlot(0).getItem().is(Items.STONE) && bag.containers.size() == 1, "Localized filter must preserve bindings and show matching stock");
            CompoundTag take = request(f.player, "RESOURCE_CLICK", 3); take.putInt("Slot", 0); take.putInt("Revision", menu.revision());
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.request(f.player, take);
            h.assertTrue(menu.getCarried().getCount() == 64 && f.chest.getItem(0).getCount() + f.chest.getItem(1).getCount() == 6, "GUI request must move one actual stack");
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.request(f.player, take);
            h.assertTrue(f.chest.getItem(0).getCount() + f.chest.getItem(1).getCount() == 6, "Replaying a request must not extract again");
            CompoundTag unbind = request(f.player, "UNBIND", 4); unbind.putUUID("Id", binding.id);
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.request(f.player, unbind);
            h.assertTrue(bag.containers.isEmpty() && f.chest.getItem(0).getCount() + f.chest.getItem(1).getCount() == 6 && menu.getCarried().getCount() == 64, "Unbind must keep source contents and the real cursor"); h.succeed();
        } finally { f.player.closeContainer(); dev.xiaoye.doraemon.retrieval.RetrievalBagService.logout(f.player.getUUID()); }
    }
    @GameTest(template = "empty") public static void specialGuiSelectionsCloseWithoutEarlyExtraction(GameTestHelper h) {
        MenuFixture f = menuFixture(h); f.menu.removed(f.player);
        f.chest.setItem(0, new ItemStack(Items.DIAMOND, 3));
        BlockPos source = f.pos.offset(2, 0, 0); h.getLevel().setBlockAndUpdate(source, Blocks.WATER.defaultBlockState());
        var data = RetrievalBagData.get(f.player.server); var bag = data.bag(f.bag);
        var area = new RetrievalBagData.AreaBinding(UUID.randomUUID(), "河流", h.getLevel().dimension().location(), source, source); bag.areas.add(area);
        Cow cow = EntityType.COW.create(h.getLevel()); cow.setPos(f.player.position()); cow.setNoAi(true); h.getLevel().addFreshEntity(cow);
        h.assertTrue(RetrievalEntities.bindHeld(f.player, f.bag, cow), "Cow binding failed");
        try {
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.open(f.player, InteractionHand.MAIN_HAND);
            var menu = (RetrievalBagMenu)f.player.containerMenu;
            menu.clicked(resourceSlot(menu, Items.DIAMOND), 0, ClickType.PICKUP, f.player);
            int fluid = resourceSlot(menu, Items.WATER_BUCKET); CompoundTag select = request(f.player, "RESOURCE_CLICK", 1);
            select.putInt("Slot", fluid); select.putInt("Revision", menu.revision());
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.request(f.player, select);
            h.assertTrue(f.player.containerMenu == f.player.inventoryMenu && area.id.equals(bag.selectedArea)
                    && h.getLevel().getFluidState(source).isSource() && f.player.getInventory().countItem(Items.WATER_BUCKET) == 0
                    && f.player.getInventory().countItem(Items.DIAMOND) == 3 && f.chest.getItem(0).isEmpty(),
                    "Fluid selection must close the GUI without taking a source or creating a bucket");
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.open(f.player, InteractionHand.MAIN_HAND);
            menu = (RetrievalBagMenu)f.player.containerMenu;
            int animal = resourceSlot(menu, Items.COW_SPAWN_EGG); select = request(f.player, "RESOURCE_CLICK", 1);
            select.putInt("Slot", animal); select.putInt("Revision", menu.revision()); var before = cow.position();
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.request(f.player, select);
            h.assertTrue(f.player.containerMenu == f.player.inventoryMenu && bag.entities.get(0).id.equals(bag.selectedEntity)
                    && bag.selectedArea == null && cow.position().equals(before) && !cow.isRemoved(), "Entity selection only records the original UUID and clears the other mode");
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.open(f.player, InteractionHand.MAIN_HAND);
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.request(f.player, request(f.player, "CANCEL_MODE", 1));
            h.assertTrue(bag.selectedEntity == null && bag.selectedArea == null && !cow.isRemoved(), "Cancel selection must preserve sources"); h.succeed();
        } finally { cow.discard(); f.player.closeContainer(); dev.xiaoye.doraemon.retrieval.RetrievalBagService.logout(f.player.getUUID()); }
    }
    @GameTest(template = "empty") public static void namingRequestsBindContainersAndAreasWithoutChangingWorld(GameTestHelper h) {
        MenuFixture f = menuFixture(h); f.menu.removed(f.player); f.player.setShiftKeyDown(true);
        BlockPos a = f.pos.offset(2, 0, 0), b = a.offset(0, 0, 2), chest = f.pos.offset(0, 0, 2);
        h.getLevel().setBlockAndUpdate(a, Blocks.STONE.defaultBlockState()); h.getLevel().setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
        var bag = RetrievalBagData.get(f.player.server).bag(f.bag);
        try {
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.targetBlock(f.player, InteractionHand.MAIN_HAND, a, Direction.UP);
            h.assertTrue(f.player.getPersistentData().getCompound("LastRetrievalSnapshot").getBoolean("Preview"), "First corner must send boundary feedback");
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.targetBlock(f.player, InteractionHand.MAIN_HAND, b, Direction.UP);
            var snapshot = f.player.getPersistentData().getCompound("LastRetrievalSnapshot");
            h.assertTrue(snapshot.getString("Pending").equals("AREA") && snapshot.getString("AreaSize").equals("1×1×3"), "Second corner must open named region confirmation");
            CompoundTag bind = request(f.player, "BIND", 1); bind.putString("Name", "自定义区域");
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.request(f.player, bind);
            h.assertTrue(bag.areas.size() == 1 && bag.areas.get(0).name.equals("自定义区域") && bag.areas.get(0).min.equals(a)
                    && bag.areas.get(0).max.equals(b) && h.getLevel().getBlockState(a).is(Blocks.STONE), "Binding must preserve name, exact corners and world");
            f.player.closeContainer(); h.getLevel().setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.targetBlock(f.player, InteractionHand.MAIN_HAND, chest, Direction.UP);
            snapshot = f.player.getPersistentData().getCompound("LastRetrievalSnapshot");
            h.assertTrue(snapshot.getString("Pending").equals("CONTAINER"), "Container binding must open a naming step");
            bind = request(f.player, "BIND", 1); bind.putString("Name", "自定义箱子");
            dev.xiaoye.doraemon.retrieval.RetrievalBagService.request(f.player, bind);
            h.assertTrue(bag.containers.size() == 2 && bag.containers.get(1).name.equals("自定义箱子") && f.player.containerMenu instanceof RetrievalBagMenu,
                    "Named confirmation must bind and return to the unified menu");
            h.succeed();
        } finally { f.player.closeContainer(); dev.xiaoye.doraemon.retrieval.RetrievalBagService.logout(f.player.getUUID()); }
    }
    @GameTest(template = "empty") public static void recallAtClickedGroundMovesTheSameLivingEntity(GameTestHelper h) {
        BlockPos ground = h.absolutePos(new BlockPos(2, 1, 2));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            h.getLevel().setBlockAndUpdate(ground.offset(x, 0, z), Blocks.STONE.defaultBlockState());
            for (int y = 1; y <= 3; y++) h.getLevel().setBlockAndUpdate(ground.offset(x, y, z), Blocks.AIR.defaultBlockState());
        }
        ServerPlayer p = player(h, ground.offset(-2, 0, -2)); UUID id = heldBag(p);
        Cow cow = EntityType.COW.create(h.getLevel()); cow.setNoAi(true); cow.setCustomName(Component.literal("原始生物")); cow.setHealth(7);
        cow.setPos(ground.getX() + 1.5, ground.getY() + 1, ground.getZ() + .5); h.getLevel().addFreshEntity(cow); UUID entityId = cow.getUUID();
        h.assertTrue(RetrievalEntities.bindHeld(p, id, cow), "Living cow binding failed");
        var bag = RetrievalBagData.get(p.server).bag(id); var binding = bag.entities.get(0); bag.selectedEntity = binding.id;
        try {
            RetrievalEntities.retrieveAt(p, id, binding, ground, Direction.UP);
            h.assertTrue(h.getLevel().getEntity(entityId) == cow && cow.getX() == ground.getX() + .5 && cow.getY() == ground.getY() + 1
                    && cow.getZ() == ground.getZ() + .5 && bag.selectedEntity == null, "Recall must target the clicked ground and move exactly the original entity");
            h.assertTrue(cow.getHealth() == 7 && cow.isNoAi() && cow.getCustomName().getString().equals("原始生物") && !binding.stored(), "Live recall must preserve health, AI, name and world existence"); h.succeed();
        } finally { cow.discard(); }
    }
    @GameTest(template = "empty") public static void forgeHandlerCatalogueOnlyCountsActuallyExtractableStock(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1));
        ItemStack[] stock = {new ItemStack(Items.DIAMOND, 5), new ItemStack(Items.IRON_INGOT, 20)};
        var handler = new net.minecraftforge.items.IItemHandler() {
            public int getSlots() { return 2; }
            public ItemStack getStackInSlot(int slot) { return stock[slot].copy(); }
            public ItemStack insertItem(int slot, ItemStack item, boolean simulate) { return item; }
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (slot == 0 || amount <= 0 || stock[slot].isEmpty()) return ItemStack.EMPTY;
                ItemStack result = stock[slot].copyWithCount(Math.min(amount, stock[slot].getCount()));
                if (!simulate) stock[slot].shrink(result.getCount()); return result;
            }
            public int getSlotLimit(int slot) { return 64; }
            public boolean isItemValid(int slot, ItemStack item) { return false; }
        };
        var capability = net.minecraftforge.common.util.LazyOptional.<net.minecraftforge.items.IItemHandler>of(() -> handler);
        java.util.function.Consumer<net.minecraftforge.event.AttachCapabilitiesEvent<net.minecraft.world.level.block.entity.BlockEntity>> listener = event -> {
            if (!event.getObject().getBlockPos().equals(pos)) return;
            event.addCapability(ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "retrieval_test_inventory"), new net.minecraftforge.common.capabilities.ICapabilityProvider() {
                @Override public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.Capability<T> cap, Direction side) {
                    return cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER ? capability.cast() : net.minecraftforge.common.util.LazyOptional.empty();
                }
            });
            event.addListener(capability::invalidate);
        };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addGenericListener(net.minecraft.world.level.block.entity.BlockEntity.class, listener);
        ServerPlayer p = player(h, pos); UUID id = heldBag(p); RetrievalBagMenu menu = null;
        try {
            h.getLevel().setBlockAndUpdate(pos, Blocks.ENCHANTING_TABLE.defaultBlockState());
            h.assertTrue(RetrievalContainers.bind(p, id, pos, "Forge 容器"), "Item handler binding failed");
            menu = new RetrievalBagMenu(1, p.getInventory(), id);
            h.assertTrue(menu.getSlot(0).getItem().is(Items.IRON_INGOT) && menu.getSlot(1).getItem().isEmpty(), "Locked handler stock must not be advertised as extractable");
            menu.clicked(0, 0, ClickType.PICKUP, p);
            h.assertTrue(menu.getCarried().getCount() == 20 && stock[1].isEmpty() && stock[0].getCount() == 5, "Forge extraction must only move real permitted stock"); h.succeed();
        } finally {
            if (menu != null) menu.removed(p); net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(listener);
            h.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()); capability.invalidate();
        }
    }
}
