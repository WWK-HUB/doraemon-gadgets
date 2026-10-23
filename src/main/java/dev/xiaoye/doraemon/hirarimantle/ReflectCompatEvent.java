package dev.xiaoye.doraemon.hirarimantle;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/** Optional mods may veto reflection, or supply an atomic adapter for a nonstandard projectile.
 * An adapter returning false MUST leave the projectile unchanged. No third-party classes are loaded here.
 */
@Cancelable
public final class ReflectCompatEvent extends Event {
    @FunctionalInterface public interface ReflectCompatAdapter {
        boolean reflect(Projectile projectile, Player defender, Vec3 velocity);
    }
    private final Projectile projectile;
    private final Player defender;
    private ReflectCompatAdapter adapter;
    public ReflectCompatEvent(Projectile projectile, Player defender, ReflectCompatAdapter adapter) {
        this.projectile = projectile; this.defender = defender; this.adapter = adapter;
    }
    public Projectile getProjectile() { return projectile; }
    public Player getDefender() { return defender; }
    public ReflectCompatAdapter getAdapter() { return adapter; }
    public void setAdapter(ReflectCompatAdapter adapter) { this.adapter = adapter; }
}
