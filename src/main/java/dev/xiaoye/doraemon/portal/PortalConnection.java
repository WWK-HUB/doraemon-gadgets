package dev.xiaoye.doraemon.portal;

import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** A proper rotation (determinant +1), never a reflection. Reverse uses the same connection ID. */
public record PortalConnection(UUID id, boolean second, PortalSurface source, PortalSurface target) {
    public Vec3 vector(Vec3 v) {
        return target.right().scale(-v.dot(source.right())).add(target.up().scale(v.dot(source.up())))
                .add(target.normal().scale(-v.dot(source.normal())));
    }
    public Vec3 point(Vec3 p) { return target.center().add(vector(p.subtract(source.center()))); }
    public PortalConnection reverse() { return new PortalConnection(id, !second, target, source); }
    public Matrix4f rotation() {
        Vec3 x=vector(new Vec3(1,0,0)), y=vector(new Vec3(0,1,0)), z=vector(new Vec3(0,0,1));
        return new Matrix4f().m00((float)x.x).m01((float)x.y).m02((float)x.z)
                .m10((float)y.x).m11((float)y.y).m12((float)y.z)
                .m20((float)z.x).m21((float)z.y).m22((float)z.z);
    }
    public void write(FriendlyByteBuf b) { b.writeUUID(id); b.writeBoolean(second); source.write(b); target.write(b); }
    public static PortalConnection read(FriendlyByteBuf b) {
        return new PortalConnection(b.readUUID(), b.readBoolean(), PortalSurface.read(b), PortalSurface.read(b));
    }
}
