package dev.xiaoye.doraemon.aircannon;

import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;

public final class AirCannonTuning {
    // Vanilla 1.20.1: player base 1 + iron sword modifier 5 = 6, without buffs.
    public static final float AIR_CANNON_BASE_DAMAGE = (float) Player.createAttributes().build()
            .getBaseValue(Attributes.ATTACK_DAMAGE) + ((SwordItem) Items.IRON_SWORD).getDamage();
    public static final int AIR_CANNON_COOLDOWN_TICKS = 8;
    public static final double AIR_CANNON_BASE_KNOCKBACK = 0.6;
    public static final float AIR_CANNON_SECONDARY_DAMAGE_MULTIPLIER = 0.75F;
    public static final double AIR_CANNON_SECONDARY_KNOCKBACK_MULTIPLIER = 0.75;
    public static final double AIR_CANNON_AOE_RADIUS = 1.0;
    public static final double AIR_PROJECTILE_SPEED = 2.5;
    public static final double AIR_PROJECTILE_MAX_DISTANCE = 32;
    public static final int AIR_PROJECTILE_LIFE_TIME = 20;
    // Collision and rendering share the outer wave radius so visible edge hits count.
    public static final float AIR_PROJECTILE_RADIUS = 0.20F;
    public static final float AIR_PROJECTILE_WIDTH = AIR_PROJECTILE_RADIUS * 2;
    public static final int RECOIL_TICKS = 6;
    public static final double MUZZLE_FORWARD = 0.75;
    public static final double MUZZLE_SIDE = 0.32;
    public static final double MUZZLE_DOWN = 0.2;
    private AirCannonTuning() {}
}
