package dev.xiaoye.doraemon.client.portal;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class PortalProjection {
    /** Replace the near plane with the exit plane, keeping only the exit world's exposed half-space. */
    public static Matrix4f clipped(Matrix4f projection, Matrix4f rotation, Vec3 eye, Vec3 center, Vec3 normal) {
        Vector4f n = rotation.transform(new Vector4f((float)normal.x, (float)normal.y, (float)normal.z, 0));
        Vec3 offset=center.subtract(eye).add(normal.scale(.005));
        Vector4f p=rotation.transform(new Vector4f((float)offset.x, (float)offset.y, (float)offset.z, 1));
        Vector4f plane=new Vector4f(n.x,n.y,n.z,-n.x*p.x-n.y*p.y-n.z*p.z);
        Vector4f q=new Matrix4f(projection).invert().transform(new Vector4f(Math.signum(plane.x),Math.signum(plane.y),1,1));
        float dot=plane.dot(q);
        if (dot <= .00001F) throw new IllegalArgumentException("Exit plane outside the view frustum");
        plane.mul(2/dot);
        return new Matrix4f(projection).m02(plane.x-projection.m03()).m12(plane.y-projection.m13())
                .m22(plane.z-projection.m23()).m32(plane.w-projection.m33());
    }
    private PortalProjection() {}
}
