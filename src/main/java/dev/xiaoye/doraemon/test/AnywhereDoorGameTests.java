package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.anywheredoor.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.*;
import java.util.UUID;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AnywhereDoorGameTests {
    public static AnywhereDoorBlockEntity place(GameTestHelper h, BlockPos pos) {
        var l = h.getLevel(); var s = GadgetRegistry.ANYWHERE_DOOR_BLOCK.get().defaultBlockState();
        l.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(pos, s); l.setBlockAndUpdate(pos.above(), s.setValue(AnywhereDoorBlock.HALF, DoubleBlockHalf.UPPER));
        var d = AnywhereDoorBlock.at(l, pos); d.placed(UUID.randomUUID(), GadgetRegistry.ANYWHERE_DOOR.get().getDefaultInstance()); return d;
    }
    @GameTest(template = "empty") public static void doorStructureAndBindingRoundTrip(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(1, 1, 1)); var d = place(h, pos); d.binding = UUID.randomUUID();
        var saved = d.saveWithFullMetadata(); var id = d.doorId; var owner = d.owner; var binding = d.binding;
        d.load(saved);
        h.assertTrue(id.equals(d.doorId) && owner.equals(d.owner) && binding.equals(d.binding), "Door identity and binding lost in NBT");
        h.assertTrue(AnywhereDoorBlock.complete(h.getLevel(), pos), "Missing upper half");
        var drops = Block.getDrops(d.getBlockState(), h.getLevel(), pos, d);
        h.assertTrue(drops.size() == 1 && drops.get(0).getTag().getUUID(AnywhereDoorBlockEntity.BINDING).equals(binding), "Binding not on single drop");
        h.assertTrue(Block.getDrops(h.getLevel().getBlockState(pos.above()), h.getLevel(), pos.above(), null).isEmpty(), "Upper half must never independently refund");
        h.getLevel().destroyBlock(pos, true);
        h.assertTrue(h.getLevel().isEmptyBlock(pos.above()), "Upper half survived lower removal"); h.succeed();
    }
    @GameTest(template = "empty") public static void upperHalfSurvivalAndCreative(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        var player = new net.minecraft.world.entity.player.Player(h.getLevel(), pos, 0,
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "DoorTest")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return getAbilities().instabuild; }
        };
        var l = h.getLevel(); var block = GadgetRegistry.ANYWHERE_DOOR_BLOCK.get();
        place(h, pos); player.getAbilities().instabuild = false;
        block.playerWillDestroy(l, pos.above(), l.getBlockState(pos.above()), player);
        var items = l.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2));
        h.assertTrue(items.stream().filter(e -> e.getItem().is(GadgetRegistry.ANYWHERE_DOOR.get())).mapToInt(e -> e.getItem().getCount()).sum() == 1, "Survival upper break must refund one");
        items.forEach(ItemEntity::discard); place(h, pos); player.getAbilities().instabuild = true;
        block.playerWillDestroy(l, pos.above(), l.getBlockState(pos.above()), player);
        h.assertTrue(l.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).isEmpty(), "Creative upper break duplicated an item"); h.succeed();
    }
    @GameTest(template = "empty") public static void waypointsArePrivateAndStable(GameTestHelper h) {
        var data = new WaypointData(); UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var dim = ResourceLocation.tryParse("minecraft:overworld");
        var w = data.create(a, "家", "二楼", dim, BlockPos.ZERO, Direction.EAST);
        h.assertTrue(data.create(a, "家", "", dim, BlockPos.ZERO, Direction.NORTH) != null, "Duplicate names should be allowed");
        h.assertTrue(data.create(a, "  ", "", dim, BlockPos.ZERO, Direction.NORTH) == null, "Blank name accepted");
        h.assertTrue(data.list(b).isEmpty() && data.find(b, w.id()) == null && !data.delete(b, w.id()) && !data.edit(b, w.id(), "偷改", ""), "Another player accessed private waypoint");
        data.edit(a, w.id(), "主基地", "交易大厅");
        var restored = WaypointData.load(data.save(new CompoundTag())); var edited = restored.find(a, w.id());
        h.assertTrue(edited.name().equals("主基地") && edited.note().equals("交易大厅") && edited.createdAt() == w.createdAt()
                && edited.pos().equals(w.pos()) && edited.facing() == Direction.EAST, "Edit/save changed stable metadata");
        restored.delete(a, w.id()); h.assertTrue(restored.find(a, w.id()) == null, "Deleted ID still resolves"); h.succeed();
    }
}
