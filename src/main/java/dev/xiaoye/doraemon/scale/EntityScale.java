package dev.xiaoye.doraemon.scale;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * Shared size state for both lights. Existing 1..8 levels retain their saved meaning.
 * <p>
 * Positive levels mean 1x..8x; zero and negative levels mean 1/2x..1/8x.
 * Physically it is applied through {@link net.minecraftforge.event.entity.EntityEvent.Size},
 * which makes the hitbox, eye height, picking box and camera follow the same number.
 */
public final class EntityScale {
    public static final int MIN_LEVEL = 1;
    public static final int MAX_LEVEL = 8;
    public static final int MIN_SHRINK_LEVEL = -6;
    /** Smooth transition length for either direction. */
    public static final int ANIMATION_TICKS = 14;
    public static final int COOLDOWN_TICKS = 15;
    /** Reach of either light in blocks. */
    public static final double RANGE = 10.0D;
    public static final int BEAM_TICKS = 8;
    private static final String LEVEL_KEY = "doraemon_gadgets:scale_level";

    /** Stored size step; missing data means the original size. */
    public static int level(LivingEntity entity) {
        CompoundTag data = entity.getPersistentData();
        return data.contains(LEVEL_KEY) ? Mth.clamp(data.getInt(LEVEL_KEY), MIN_SHRINK_LEVEL, MAX_LEVEL) : MIN_LEVEL;
    }

    public static float multiplier(int level) {
        return level >= MIN_LEVEL ? level : 1.0F / (2 - level);
    }

    /** Stores the target step on the entity itself, so it survives save/load and chunk unload. */
    public static void setLevel(LivingEntity entity, int level) {
        int clamped = Mth.clamp(level, MIN_SHRINK_LEVEL, MAX_LEVEL);
        if (clamped == MIN_LEVEL) entity.getPersistentData().remove(LEVEL_KEY);
        else entity.getPersistentData().putInt(LEVEL_KEY, clamped);
    }

    /** Ease-out: obviously moving at the start, settling into the target size. */
    public static float easeOut(float progress) {
        float remaining = 1.0F - progress;
        return 1.0F - remaining * remaining * remaining;
    }

    /**
     * One size transition. Both sides keep their own instance and only the clock differs:
     * the server starts it when the pulse is accepted, clients when the sync arrives.
     */
    public record Animation(float from, float to, long startTick) {
        public float scaleAt(long gameTime, float partialTick) {
            float progress = Mth.clamp((gameTime - startTick + partialTick) / ANIMATION_TICKS, 0.0F, 1.0F);
            return from + (to - from) * easeOut(progress);
        }

        public boolean finished(long gameTime) {
            return gameTime - startTick >= ANIMATION_TICKS;
        }
    }

    private EntityScale() {}
}
