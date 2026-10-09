package dev.xiaoye.doraemon.gravitypaint;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 六方向重力的统一数学，玩家与掉落物共用。
 *
 * <p>约定：{@code gravity} 表示「主观下方」的世界方向，等于所属油漆面法向量的反向
 * （方块顶面被刷 → DOWN，底面被刷 → UP，东侧面被刷 → WEST）。</p>
 */
public final class GravityDirectionUtil {
    /** 稳定顺序，网络与存档都按这个序号传递（与 {@link Direction} 的枚举序号一致）。 */
    public static final Direction[] ORDER = {
            Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    public static final Vec3 WORLD_UP = new Vec3(0.0D, 1.0D, 0.0D);

    public static Direction byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < ORDER.length ? ORDER[ordinal] : Direction.DOWN;
    }

    /** 油漆面 → 它所产生的主观重力方向。 */
    public static Direction forFace(Direction face) { return face.getOpposite(); }

    /** 主观重力 → 支撑它的油漆面（法向量）。 */
    public static Direction surfaceFace(Direction gravity) { return gravity.getOpposite(); }

    /** 主观「下」的世界向量。 */
    public static Vec3 down(Direction gravity) { return Vec3.atLowerCornerOf(gravity.getNormal()); }

    /** 主观「上」的世界向量。 */
    public static Vec3 up(Direction gravity) { return down(gravity).reverse(); }

    /** 世界水平朝向，与 vanilla {@code getInputVector} 的约定一致（yaw = 0 时朝 +Z）。 */
    public static Vec3 horizontalFacing(float yaw) {
        float f = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(f), 0.0D, Mth.cos(f));
    }

    /**
     * 把原始 WASD 输入 (xxa, zza) 映射到当前主观平面的世界向量。
     * 与 vanilla 一样先按 yaw 取「主观前方」，再投影到主观平面；返回长度 ≤ 1。
     */
    public static Vec3 inputDirection(Direction gravity, float yaw, Vec3 raw) {
        return toWorld(inputDirection(WORLD_UP, yaw, raw), gravity);
    }

    /** Cardinal physical frames use exact basis vectors; never round world coordinates to floats. */
    public static Vec3 toWorld(Vec3 local, Direction gravity) {
        if (gravity == Direction.DOWN) return local;
        Quaternionf rotation = modelRotation(up(gravity));
        Vector3f x = rotation.transform(new Vector3f(1, 0, 0));
        Vector3f y = rotation.transform(new Vector3f(0, 1, 0));
        Vector3f z = rotation.transform(new Vector3f(0, 0, 1));
        return new Vec3(local.x * Math.rint(x.x) + local.y * Math.rint(y.x) + local.z * Math.rint(z.x),
                local.x * Math.rint(x.y) + local.y * Math.rint(y.y) + local.z * Math.rint(z.y),
                local.x * Math.rint(x.z) + local.y * Math.rint(y.z) + local.z * Math.rint(z.z));
    }

    public static Vec3 toLocal(Vec3 world, Direction gravity) {
        return new Vec3(world.dot(toWorld(new Vec3(1, 0, 0), gravity)),
                world.dot(up(gravity)), world.dot(toWorld(new Vec3(0, 0, 1), gravity)));
    }

    /** 用当前过渡中的主观上方旋转原版控制坐标系，避免正对墙时 W 失去方向。 */
    public static Vec3 inputDirection(Vec3 subjectUp, float yaw, Vec3 raw) {
        Vec3 up = subjectUp.normalize();
        Vec3 forward = rotate(horizontalFacing(yaw), up).normalize();
        Vec3 left = up.cross(forward);
        Vec3 wish = left.scale(raw.x).add(forward.scale(raw.z));
        return wish.lengthSqr() > 1.0D ? wish.normalize() : wish;
    }

    public static Vec3 rotate(Vec3 world, Vec3 subjectUp) {
        Vector3f v = new Vector3f((float) world.x, (float) world.y, (float) world.z);
        modelRotation(subjectUp).transform(v);
        return new Vec3(v.x, v.y, v.z);
    }

    /** 去掉沿 {@code axis} 的分量。 */
    public static Vec3 project(Vec3 v, Vec3 axis) { return v.subtract(axis.scale(v.dot(axis))); }

    /** 沿重力轴的速度分量（正数 = 正在朝主观下方移动）。 */
    public static double alongGravity(Vec3 v, Direction gravity) { return v.dot(down(gravity)); }

    /** 把速度按「主观平面 / 重力轴」两个方向分别缩放后重新合成。 */
    public static Vec3 scaleAxes(Vec3 v, Direction gravity, double planeScale, double axisScale) {
        Vec3 g = down(gravity);
        double along = v.dot(g);
        return project(v, g).scale(planeScale).add(g.scale(along * axisScale));
    }

    /** 沿重力轴替换速度分量，保留主观平面分量。 */
    public static Vec3 withAlong(Vec3 v, Direction gravity, double along) {
        Vec3 g = down(gravity);
        return project(v, g).add(g.scale(along));
    }

    /**
     * 摄像机滚转角（度）：把主观「上」放到屏幕正上方。
     *
     * @param viewUp    屏幕正上方向对应的世界向量（原版取景框的 up）
     * @param viewRight 屏幕正右方向对应的世界向量
     */
    public static float cameraRoll(Vec3 subjectUp, Vec3 viewUp, Vec3 viewRight) {
        double sin = subjectUp.dot(viewRight);
        double cos = subjectUp.dot(viewUp);
        return (float) Math.toDegrees(Math.atan2(sin, cos));
    }

    /** 模型旋转：把「世界竖直」转到主观「上」，用于第三人称玩家与掉落物的姿态。 */
    public static Quaternionf modelRotation(Vec3 subjectUp) {
        return new Quaternionf().rotationTo(
                new Vector3f(0.0F, 1.0F, 0.0F),
                new Vector3f((float) subjectUp.x, (float) subjectUp.y, (float) subjectUp.z));
    }

    /** 平滑逼近：沿最短弧把 {@code current} 转向 {@code target}，{@code amount ∈ [0,1]}。 */
    public static Vec3 approach(Vec3 current, Vec3 target, float amount) {
        if (amount <= 0.0F) return current;
        if (amount >= 1.0F) return target;
        double dot = Mth.clamp(current.dot(target), -1.0D, 1.0D);
        if (dot > 0.999999D) return target;
        Vec3 axis = current.cross(target);
        double angle = Math.acos(dot);
        if (axis.lengthSqr() < 1.0E-9D) axis = perpendicular(current);
        axis = axis.normalize();
        Vector3f v = new Vector3f((float) current.x, (float) current.y, (float) current.z);
        v.rotateAxis((float) (angle * amount), (float) axis.x, (float) axis.y, (float) axis.z);
        return new Vec3(v.x, v.y, v.z);
    }

    private static Vec3 perpendicular(Vec3 v) {
        Vec3 axis = Math.abs(v.y) < 0.9D ? WORLD_UP : new Vec3(1.0D, 0.0D, 0.0D);
        return v.cross(axis);
    }

    private GravityDirectionUtil() {}
}
