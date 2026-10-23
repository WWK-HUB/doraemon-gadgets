package dev.xiaoye.doraemon.portal;

import dev.xiaoye.doraemon.client.portal.PortalProjection;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PortalTransformTest {
    private PortalSurface surface(Direction n, Vec3 c) {
        return new PortalSurface(ResourceLocation.parse("minecraft:overworld"), c, n, 1, 2, false);
    }
    @Test void allOrientationsRoundTripAndNeverMirror() {
        for (var a:Direction.values()) for (var b:Direction.values()) {
            var link=new PortalConnection(UUID.randomUUID(),false,surface(a,new Vec3(4,60,8)),surface(b,new Vec3(-2000,70,900)));
            var point=new Vec3(5.1,61.4,7.2);
            assertTrue(point.distanceTo(link.reverse().point(link.point(point)))<1e-9);
            assertEquals(1,link.rotation().determinant(),1e-6);
            assertTrue(link.vector(link.source().normal()).distanceTo(link.target().normal().scale(-1))<1e-9);
        }
    }
    @Test void straightWallRingPreservesWorldOrientation() {
        for(var n:Direction.values()) {
            var c=new PortalConnection(UUID.randomUUID(),false,surface(n,Vec3.ZERO),surface(n.getOpposite(),new Vec3(8,8,8)));
            assertEquals(new Vec3(.2,.3,.4),c.vector(new Vec3(.2,.3,.4)));
        }
    }
    @Test void exitNearPlaneRejectsWallAndKeepsDestination() {
        var projection=new Matrix4f().perspective((float)Math.toRadians(70),1.6F,.05F,100);
        var clipped=PortalProjection.clipped(projection,new Matrix4f(),Vec3.ZERO,new Vec3(0,0,-4),new Vec3(0,0,-1));
        var wall=clipped.transform(new Vector4f(0,0,-3,1));
        var world=clipped.transform(new Vector4f(0,0,-5,1));
        assertTrue(wall.z < -wall.w);
        assertTrue(world.z >= -world.w && world.z <= world.w);
    }
}
