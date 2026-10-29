package dev.xiaoye.doraemon.gourmet;

import com.google.gson.*;
import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.*;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.*;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

/** Server-side discovery once per data reload. No client menu can extend this catalogue. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class GourmetFoodCatalog extends SimpleJsonResourceReloadListener {
    public static final TagKey<Item> ALLOW = tag("doraemon_gadgets:gourmet_food_allow");
    public static final TagKey<Item> DENY = tag("doraemon_gadgets:gourmet_food_deny");
    private record Rule(Set<ResourceLocation> allow, Set<ResourceLocation> deny,
                        Set<ResourceLocation> allowTags, Set<ResourceLocation> denyTags, Set<String> trustedClasses) {}
    public record Catalog(int revision, List<ResourceLocation> items, Set<ResourceLocation> allowed) {}
    private static final Map<MinecraftServer, Catalog> CACHE = new WeakHashMap<>();
    private static List<Rule> rules = List.of();
    private static int generation;
    private static final Set<Item> NEVER_AUTO = Set.of(Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE,
            Items.CHORUS_FRUIT, Items.SUSPICIOUS_STEW);
    public GourmetFoodCatalog() { super(new Gson(), "gourmet_food_rules"); }
    private static TagKey<Item> tag(String id) { return TagKey.create(Registries.ITEM, ResourceLocation.parse(id)); }
    @SubscribeEvent public static void listeners(AddReloadListenerEvent event) { event.addListener(new GourmetFoodCatalog()); }
    @SubscribeEvent public static void tags(TagsUpdatedEvent event) {
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) invalidate();
    }
    private static void invalidate() { generation++; CACHE.clear(); }
    private static Set<ResourceLocation> ids(JsonObject json, String key) {
        Set<ResourceLocation> result = new HashSet<>();
        if (json.has(key)) for (JsonElement value : json.getAsJsonArray(key)) result.add(ResourceLocation.parse(value.getAsString()));
        return Set.copyOf(result);
    }
    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<Rule> next = new ArrayList<>();
        files.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            try {
                JsonObject j = entry.getValue().getAsJsonObject(); Set<String> trusted = new HashSet<>();
                if (j.has("trusted_consumption_classes")) for (var value : j.getAsJsonArray("trusted_consumption_classes")) trusted.add(value.getAsString());
                next.add(new Rule(ids(j,"allow"),ids(j,"deny"),ids(j,"allow_tags"),ids(j,"deny_tags"),Set.copyOf(trusted)));
            } catch (RuntimeException bad) {
                com.mojang.logging.LogUtils.getLogger().warn("Ignoring invalid gourmet food rule {}", entry.getKey(), bad);
            }
        });
        rules = List.copyOf(next); invalidate();
    }
    public static Catalog get(MinecraftServer server) {
        Catalog current = CACHE.get(server);
        if (current != null && current.revision == generation) return current;
        List<ResourceLocation> allowed = new ArrayList<>();
        for (var entry : ForgeRegistries.ITEMS.getEntries()) if (permitted(entry.getKey().location(), entry.getValue())) allowed.add(entry.getKey().location());
        allowed.sort(Comparator.comparing(ResourceLocation::toString));
        current = new Catalog(generation, List.copyOf(allowed), Set.copyOf(allowed)); CACHE.put(server, current); return current;
    }
    public static boolean permits(MinecraftServer server, ResourceLocation id) { return get(server).allowed.contains(id); }
    public static boolean permitted(ResourceLocation id, Item item) {
        if (item == null || item == Items.AIR) return false;
        try {
            ItemStack stack = item.getDefaultInstance();
            if (stack.isEmpty() || stack.is(DENY)) return false;
            // Denials from any rule win over all grants, including adapter grants.
            for (Rule r : rules) if (r.deny.contains(id) || r.denyTags.stream().anyMatch(t -> stack.is(tag(t.toString())))) return false;
            boolean explicit = stack.is(ALLOW) || rules.stream().anyMatch(r -> r.allow.contains(id)
                    || r.allowTags.stream().anyMatch(t -> stack.is(tag(t.toString()))));
            var food = stack.getFoodProperties(null);
            if (item == Items.CAKE) return explicit; // Placed cake has no FoodProperties in 1.20.1.
            if (food == null || food.getNutrition() <= 0) return false;
            if (explicit) return true;
            if (NEVER_AUTO.contains(item) || stack.hasTag() || stack.serializeNBT().contains("ForgeCaps") || !food.getEffects().isEmpty()) return false;
            // Custom consumption callbacks can grant permanent powers with otherwise ordinary food stats.
            for(var callback:List.of(
                    net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(Item.class,"m_7203_",net.minecraft.world.level.Level.class,net.minecraft.world.entity.player.Player.class,net.minecraft.world.InteractionHand.class),
                    net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(Item.class,"m_5929_",net.minecraft.world.level.Level.class,net.minecraft.world.entity.LivingEntity.class,ItemStack.class,int.class))) {
                if(item.getClass().getMethod(callback.getName(),callback.getParameterTypes()).getDeclaringClass()!=Item.class)return false;
            }
            String finish = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(Item.class, "m_5922_", ItemStack.class,
                    net.minecraft.world.level.Level.class, net.minecraft.world.entity.LivingEntity.class).getName();
            Class<?> implementation = item.getClass().getMethod(finish, ItemStack.class, net.minecraft.world.level.Level.class,
                    net.minecraft.world.entity.LivingEntity.class).getDeclaringClass();
            return implementation == Item.class || implementation == BowlFoodItem.class
                    || item.getClass()==implementation&&rules.stream().anyMatch(r -> r.trustedClasses.contains(implementation.getName()));
        } catch (RuntimeException | ReflectiveOperationException unsupported) { return false; }
    }
    /** A fresh stack built exclusively from the server registry, never from a submitted stack/NBT. */
    public static ItemStack create(MinecraftServer server, ResourceLocation id) {
        if (!permits(server,id)) return ItemStack.EMPTY;
        Item item = ForgeRegistries.ITEMS.getValue(id); return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }
}
