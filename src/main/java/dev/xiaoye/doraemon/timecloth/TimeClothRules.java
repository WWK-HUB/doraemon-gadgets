package dev.xiaoye.doraemon.timecloth;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

/** Explicit data-pack extensions under data/<namespace>/time_cloth_rules/*.json, no optional class links. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class TimeClothRules extends SimpleJsonResourceReloadListener {
    public static final TagKey<Item> ITEM_DENY = TagKey.create(Registries.ITEM, id("time_cloth_item_deny"));
    public static final TagKey<Block> BLOCK_DENY = TagKey.create(Registries.BLOCK, id("time_cloth_block_deny"));
    public static final TagKey<EntityType<?>> ANIMAL_DENY = TagKey.create(Registries.ENTITY_TYPE, id("time_cloth_animal_deny"));
    private record Rule(Block block, IntegerProperty age, List<Integer> stages, Block past, Block future, int cost) {}
    private static volatile Map<Block, Rule> rules = Map.of();
    private TimeClothRules() { super(new com.google.gson.Gson(), "time_cloth_rules"); }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, path); }
    @SubscribeEvent public static void reload(AddReloadListenerEvent event) { event.addListener(new TimeClothRules()); }
    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<Block, Rule> next = new HashMap<>();
        for (var entry : files.entrySet()) try {
            JsonObject json = entry.getValue().getAsJsonObject();
            Block block = block(json.get("block").getAsString());
            IntegerProperty age = null; List<Integer> stages = new ArrayList<>();
            Block past = null, future = null;
            if (json.has("property")) {
                if (!(block.getStateDefinition().getProperty(json.get("property").getAsString()) instanceof IntegerProperty p))
                    throw new IllegalArgumentException("Growth property must be an integer");
                age = p;
                for (var value : json.getAsJsonArray("stages")) stages.add(value.getAsInt());
                if (stages.size() < 2 || new HashSet<>(stages).size() != stages.size() || !p.getPossibleValues().containsAll(stages))
                    throw new IllegalArgumentException("Invalid stage mapping");
            } else {
                if (json.has("past")) past = block(json.get("past").getAsString());
                if (json.has("future")) future = block(json.get("future").getAsString());
                if (past == null && future == null) throw new IllegalArgumentException("Empty block mapping");
                for (Block target : new Block[]{past, future}) if (target != null) {
                    if (!new HashSet<>(block.getStateDefinition().getProperties()).equals(new HashSet<>(target.getStateDefinition().getProperties())))
                        throw new IllegalArgumentException("Block properties must match exactly");
                    if (unsafe(target.defaultBlockState())) throw new IllegalArgumentException("Unsafe block target");
                }
            }
            int cost = json.has("cost") ? json.get("cost").getAsInt() : age == null ? 2 : 1;
            if (cost < 1 || cost > 256 || unsafe(block.defaultBlockState())) throw new IllegalArgumentException("Unsafe rule");
            next.put(block, new Rule(block, age, List.copyOf(stages), past, future, cost));
        } catch (RuntimeException error) { com.mojang.logging.LogUtils.getLogger().warn("Skipping unsafe time cloth rule {}: {}", entry.getKey(), error.getMessage()); }
        rules = Map.copyOf(next);
    }
    private static Block block(String name) {
        ResourceLocation id = ResourceLocation.parse(name);
        if (!ForgeRegistries.BLOCKS.containsKey(id)) throw new IllegalArgumentException("Missing block " + id);
        return ForgeRegistries.BLOCKS.getValue(id);
    }
    private static boolean unsafe(BlockState state) {
        return state.hasBlockEntity() || state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF);
    }
    static TimeClothChanges.BlockChange block(BlockState old, boolean forward) {
        Rule rule = rules.get(old.getBlock());
        if (rule == null) return null;
        BlockState next = old;
        if (rule.age != null) {
            int index = rule.stages.indexOf(old.getValue(rule.age)), to = index + (forward ? 1 : -1);
            if (index >= 0 && to >= 0 && to < rule.stages.size()) next = old.setValue(rule.age, rule.stages.get(to));
        } else {
            Block target = forward ? rule.future : rule.past;
            if (target != null) next = target.withPropertiesOf(old);
        }
        if (unsafe(next) || next.is(BLOCK_DENY)) return new TimeClothChanges.BlockChange(TimeClothChanges.Reason.UNSUPPORTED, old, 0);
        return new TimeClothChanges.BlockChange(next.equals(old) ? TimeClothChanges.Reason.LIMIT : TimeClothChanges.Reason.READY, next, rule.cost);
    }
}
