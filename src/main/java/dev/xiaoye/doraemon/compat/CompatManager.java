package dev.xiaoye.doraemon.compat;

import com.mojang.logging.LogUtils;
import dev.xiaoye.doraemon.adaptationlight.EnvironmentalAdaptation;
import dev.xiaoye.doraemon.equipment.GadgetEquipment;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import org.apache.maven.artifact.versioning.VersionRange;
import org.slf4j.Logger;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Only guarded adapter class names are kept here: missing mods never resolve their API classes. */
public final class CompatManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    public record Status(String version, String state, String detail) {}
    private static final Map<String, Status> STATUS = new LinkedHashMap<>();
    private static EquipmentCompatAdapter equipment;
    private static boolean patchouli;
    private static boolean initialized;

    public static void setup(FMLCommonSetupEvent event) { event.enqueueWork(CompatManager::initialize); }
    private static void initialize() {
        if (initialized) return;
        initialized = true;
        environment("cold_sweat", "[2.4.3.2]", CompatConfig.COLD_SWEAT.get(), "ColdSweatAdapter");
        environment("toughasnails", "[9.2.0.171]", CompatConfig.TOUGH_AS_NAILS.get(), "ToughAsNailsAdapter");
        equipment = load("curios", "[5.14.1+1.20.1]", CompatConfig.CURIOS.get(), "CuriosAdapter", EquipmentCompatAdapter.class, EquipmentCompatAdapter::initialize);
        patchouli = load("patchouli", "[1.20.1-85-FORGE]", true, "PatchouliAdapter", Object.class, value -> {}) != null;
        note("pehkui", "PENDING", "3.8.2 and 3.7.12 fail Forge 47.4.10 development bootstrap in upstream ScreenHandlerMixin; no scale adapter enabled.");
        note("mekanism", "PENDING", "10.4 radiation API has no contextual entity shielding hook; dose data is preserved.");
        note("accessories", "UNSUPPORTED", "Native Accessories API is not enabled; use verified Curios 5.14.1 on Forge 1.20.1. Only one equipment adapter is initialized.");
        note("trinkets", "PENDING", "No matching 1.20.1 Forge release verified.");
        for (String mod : new String[]{"gravitychanger", "gravity_api", "walljump"})
            note(mod, "CONFLICT", "Player movement/camera overlap; no physics adapter enabled.");
    }
    private static void environment(String id, String versions, boolean enabled, String adapter) {
        load(id, versions, enabled, adapter, EnvironmentCompatAdapter.class, value -> value.initialize(EnvironmentalAdaptation.effect()));
    }
    private static <T> T load(String id, String versions, boolean enabled, String name, Class<T> api, java.util.function.Consumer<T> initialize) {
        var mod = ModList.get().getModContainerById(id);
        if (mod.isEmpty()) { record(id, "", "ABSENT", "Optional adapter not loaded"); return null; }
        var version = mod.get().getModInfo().getVersion();
        try {
            if (!enabled) { record(id, version.toString(), "DISABLED", "Disabled by startup configuration"); return null; }
            if (!VersionRange.createFromVersionSpec(versions).containsVersion(version)) {
                record(id, version.toString(), "UNSUPPORTED_VERSION", "Verified API range: " + versions); return null;
            }
            T value = api.cast(Class.forName("dev.xiaoye.doraemon.compat.adapter." + name).getConstructor().newInstance());
            initialize.accept(value);
            record(id, version.toString(), "ENABLED", name);
            return value;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | org.apache.maven.artifact.versioning.InvalidVersionSpecificationException failure) {
            failed(id, failure); return null;
        }
    }
    private static void note(String id, String state, String detail) {
        ModList.get().getModContainerById(id).ifPresent(mod -> record(id, mod.getModInfo().getVersion().toString(), state, detail));
    }
    private static void record(String id, String version, String state, String detail) {
        STATUS.put(id, new Status(version, state, detail));
        LOGGER.info("Compatibility {} {}: {} ({})", id, version, state, detail);
    }
    private static void failed(String id, Throwable failure) {
        STATUS.put(id, new Status(ModList.get().getModContainerById(id).map(m -> m.getModInfo().getVersion().toString()).orElse(""), "FAILED", failure.toString()));
        LOGGER.error("Optional compatibility adapter {} failed; native gadget behavior remains available", id, failure);
    }
    public static Map<String, Status> statuses() { return Collections.unmodifiableMap(STATUS); }
    public static List<GadgetEquipment.Equipped> equipment(LivingEntity entity) {
        return equipment == null ? List.of() : equipment.equipped(entity);
    }
    public static boolean hasTakeCopter(LivingEntity entity) {
        return equipment(entity).stream().anyMatch(slot -> (slot.slot().equals("head") || slot.slot().equals("hat"))
                && (slot.stack().is(HeadAttachments.Type.TAKE_COPTER.item())
                || HeadAttachments.has(slot.stack(), HeadAttachments.Type.TAKE_COPTER)));
    }
    public static boolean canOpenEncyclopedia() { return patchouli; }
    private CompatManager() {}
}
