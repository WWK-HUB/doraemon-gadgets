package dev.xiaoye.doraemon.gravitypaint;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** 单个实体的主观重力状态：当前重力方向、锁定的支撑面、Fall Distance 与落地判断。 */
public final class GravityState {
    private Direction gravity = Direction.DOWN;
    private PaintSurface surface;
    private float fallDistance;
    private boolean grounded;
    /** 本 tick 被碰撞挡住的方向（位掩码，= 阻挡面的法向量），用来判断是否正压着某个表面。 */
    private int blockedMask;
    private Vec3 serverPosition;
    private long lastServerSequence = -1;

    public Direction gravity() { return gravity; }

    public Vec3 down() { return GravityDirectionUtil.down(gravity); }

    public Vec3 up() { return GravityDirectionUtil.up(gravity); }

    public boolean acceptServerSequence(long sequence) {
        if (sequence <= lastServerSequence) return false;
        lastServerSequence = sequence;
        return true;
    }

    /** 是否处于需要自定义运动的重力油漆状态（主观下方不是世界下方）。 */
    public boolean tilted() { return gravity != Direction.DOWN; }

    public boolean locked() { return surface != null; }

    /** 当前主观地面上锁的方向（未锁定时为普通重力）。 */
    public Direction lockedGravity() { return surface == null ? Direction.DOWN : gravity; }

    public PaintSurface surface() { return surface; }

    public void lock(PaintSurface target) {
        if (this.gravity != target.gravity()) {
            this.fallDistance = 0.0F;
            this.grounded = false;
            this.blockedMask = 0;
            this.serverPosition = null;
        }
        this.surface = target;
        this.gravity = target.gravity();
    }

    public void unlock() {
        this.surface = null;
        this.gravity = Direction.DOWN;
        this.grounded = false;
        this.blockedMask = 0;
        this.fallDistance = 0.0F;
        this.serverPosition = null;
    }

    public float fallDistance() { return fallDistance; }

    public void setFallDistance(float value) { this.fallDistance = value; }

    public void addFall(double distance) { this.fallDistance += (float) distance; }

    public boolean grounded() { return grounded; }

    public void setGrounded(boolean value) { this.grounded = value; }

    public int blockedMask() { return blockedMask; }

    public void setBlockedMask(int mask) { this.blockedMask = mask; }

    public Vec3 serverPosition() { return serverPosition; }

    public void setServerPosition(Vec3 position) { this.serverPosition = position; }

    public boolean blockedAgainst(Direction face) { return (blockedMask & GravityPaintData.bit(face)) != 0; }
}
