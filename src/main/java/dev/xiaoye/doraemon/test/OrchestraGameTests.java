package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import com.mojang.authlib.GameProfile;
import dev.xiaoye.doraemon.orchestra.OrchestraEntity;
import dev.xiaoye.doraemon.orchestra.OrchestraLedger;
import dev.xiaoye.doraemon.orchestra.TrackMetadata;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.lang.reflect.Method;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OrchestraGameTests {
    private static final Method FOLLOW;
    static {
        try {
            FOLLOW = OrchestraEntity.class.getDeclaredMethod("follow", ServerPlayer.class);
            FOLLOW.setAccessible(true);
        } catch (ReflectiveOperationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }
    private static void follow(OrchestraEntity entity, ServerPlayer player) {
        try {
            FOLLOW.invoke(entity, player);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }
    private static OrchestraEntity spawn(GameTestHelper helper) {
        OrchestraEntity entity = GadgetRegistry.ORCHESTRA_ENTITY.get().create(helper.getLevel());
        entity.setOwner(UUID.randomUUID());
        Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 1)));
        entity.setPos(pos); OrchestraLedger.get(helper.getLevel().getServer()).register(entity);
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }
    @GameTest(template = "empty") public static void playlistSurvivesRecallAndReplacement(GameTestHelper helper) {
        OrchestraEntity entity = spawn(helper);
        TrackMetadata first = new TrackMetadata(123, "第一首", "歌手甲", 200);
        TrackMetadata second = new TrackMetadata(456, "第二首", "歌手乙", 180);
        entity.addTrack(first); entity.addTrack(second); entity.select(1);
        entity.setMode(OrchestraEntity.Mode.SHUFFLE.ordinal());
        entity.setBuff(OrchestraEntity.Buff.STRENGTH.ordinal());
        var configuration = entity.saveConfiguration();
        configuration.putBoolean("FollowPreference", false); entity.loadConfiguration(configuration);
        ItemStack returned = entity.recall();
        helper.assertTrue(returned.is(GadgetRegistry.ORCHESTRA.get()) && returned.getCount() == 1, "Recall returns exactly one orchestra");
        helper.assertTrue(entity.isRemoved() && OrchestraLedger.get(helper.getLevel().getServer()).retired(entity.getUUID()), "Old orchestra ID must be retired");
        OrchestraEntity replacement = GadgetRegistry.ORCHESTRA_ENTITY.get().create(helper.getLevel());
        replacement.setOwner(UUID.randomUUID()); replacement.loadConfiguration(returned.getTag().getCompound("Orchestra"));
        helper.assertTrue(replacement.tracks().equals(java.util.List.of(first, second)), "Playlist metadata survives the item");
        helper.assertTrue(replacement.selected() == 1 && replacement.mode() == OrchestraEntity.Mode.SHUFFLE
                && replacement.buff() == OrchestraEntity.Buff.STRENGTH, "Selection, mode and Buff survive recall");
        helper.assertTrue(!replacement.saveConfiguration().getBoolean("FollowPreference"), "Stationary preference survives recall");
        helper.assertTrue(entity.recall().isEmpty(), "A retired entity cannot refund another item");
        helper.succeed();
    }
    @GameTest(template = "empty") public static void staleDimensionCopyIsDiscarded(GameTestHelper helper) {
        OrchestraEntity entity = spawn(helper);
        OrchestraLedger ledger = OrchestraLedger.get(helper.getLevel().getServer());
        OrchestraLedger.Entry entry = ledger.find(entity.getUUID());
        helper.assertTrue(entry != null, "Placed entity is registered in the ledger");
        ledger.move(entity.getUUID(), entry, ResourceLocation.parse("minecraft:the_nether"));
        entity.tick();
        helper.assertTrue(entity.isRemoved(), "The old dimension copy must be discarded");
        helper.assertTrue(ledger.find(entity.getUUID()).dimension().toString().equals("minecraft:the_nether"), "Old copy cannot restore its old dimension");
        helper.succeed();
    }
    @GameTest(template = "empty") public static void invalidTracksCannotEnterPlaylist(GameTestHelper helper) {
        OrchestraEntity entity = spawn(helper);
        entity.addTrack(new TrackMetadata(0, "invalid", "", 180));
        entity.addTrack(new TrackMetadata(1, "valid", "artist", 120));
        entity.addTrack(new TrackMetadata(1, "duplicate", "artist", 120));
        entity.addTrack(new TrackMetadata(2, "too long", "artist", 8000));
        helper.assertTrue(entity.tracks().size() == 1 && entity.tracks().get(0).id() == 1,
                "Only validated, distinct track IDs may be stored");
        helper.succeed();
    }
    @GameTest(template = "door_arena", batch = "orchestraMovement", timeoutTicks = 100)
    public static void walksTowardsNearbyOwnerBeforeTeleporting(GameTestHelper helper) {
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "orchestra-test"));
        Vec3 playerSpot = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(10, 0, 4)));
        player.setPos(playerSpot);
        OrchestraEntity entity = GadgetRegistry.ORCHESTRA_ENTITY.get().create(helper.getLevel());
        entity.setOwner(player.getUUID());
        Vec3 start = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 0, 4)));
        entity.setPos(start);
        OrchestraLedger.get(helper.getLevel().getServer()).register(entity);
        helper.assertTrue(helper.getLevel().addFreshEntity(entity), "Orchestra must spawn");

        Vec3[] previous = {entity.position()};
        helper.onEachTick(() -> {
            follow(entity, player);
            helper.assertTrue(entity.position().distanceTo(previous[0]) < 1.5,
                    "Orchestra should walk, not jump to the owner at ordinary distance");
            previous[0] = entity.position();
        });
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(entity.position().distanceTo(start) > 1.5,
                    "Orchestra should approach an owner seven blocks away");
            helper.assertTrue(entity.distanceToSqr(player) < start.distanceToSqr(player.position()),
                    "Orchestra should be closer to its owner");
            entity.recall();
            helper.succeed();
        });
    }
}
