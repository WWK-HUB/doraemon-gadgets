package dev.xiaoye.doraemon.takecopter;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FlightPhysicsTest {
    @Test void gradualTakeoffAndTerminalSpeed() {
        double velocity = FlightPhysics.nextLiftVelocity(0, true, false);
        assertEquals(0.04, velocity, 1e-9);
        for (int tick = 1; tick < 8; tick++) {
            double next = FlightPhysics.nextLiftVelocity(velocity, false, false);
            assertTrue(next >= velocity);
            assertTrue(next - velocity <= 0.040000001);
            assertTrue(next <= 0.32);
            velocity = next;
        }
        assertEquals(0.32, velocity, 1e-9);
        assertEquals(0.32, FlightPhysics.nextLiftVelocity(velocity, false, false), 1e-9);
    }
    @Test void aFallMustBeBrakedInsteadOfInstantlyReversed() {
        double velocity = -1.2;
        for (int tick = 0; tick < 20; tick++) velocity = FlightPhysics.nextLiftVelocity(velocity, false, false);
        assertEquals(-0.4, velocity, 1e-9);
        assertTrue(velocity < 0);
    }
    @Test void releaseRetainsInertiaThenGravityWins() {
        double velocity = FlightPhysics.coast(0.32);
        assertTrue(velocity > 0 && velocity < 0.32);
        for (int tick = 0; tick < 4; tick++) velocity = FlightPhysics.coast(velocity);
        assertTrue(velocity < 0);
    }
    @Test void ceilingsDiscardStoredUpwardMomentum() {
        assertEquals(0.04, FlightPhysics.nextLiftVelocity(0.32, false, true), 1e-9);
    }
    @Test void horizontalThrustFollowsYawWithoutDiagonalAdvantage() {
        var straight = FlightPhysics.horizontalBoost(0, 0, 0, 1, 90, false);
        assertEquals(-0.04, straight.x(), 1e-9);
        assertEquals(0, straight.z(), 1e-9);
        var diagonal = FlightPhysics.horizontalBoost(0, 0, 1, 1, 0, false);
        assertEquals(0.04, Math.hypot(diagonal.x(), diagonal.z()), 1e-9);
    }
    @Test void assistIsBoundedButDoesNotEraseExternalMomentum() {
        var atLimit = FlightPhysics.horizontalBoost(0, 0.54, 0, 1, 0, false);
        assertEquals(0.5612, atLimit.z() + 0.0196, 1e-9);
        var external = FlightPhysics.horizontalBoost(0, 0.8, 0, 1, 0, false);
        assertEquals(0.8, external.z(), 1e-9);
        var released = FlightPhysics.horizontalBoost(0.1, 0.2, 0, 0, 0, false);
        assertEquals(0.1, released.x(), 1e-9);
        assertEquals(0.2, released.z(), 1e-9);
    }
    @Test void invalidInputCannotAmplifyThrust() {
        var oversized = FlightPhysics.horizontalBoost(0, 0, 100, 100, 0, false);
        assertEquals(0.04, Math.hypot(oversized.x(), oversized.z()), 1e-9);
        var invalid = FlightPhysics.horizontalBoost(0, 0, Float.NaN, Float.POSITIVE_INFINITY, 0, false);
        assertEquals(0, Math.hypot(invalid.x(), invalid.z()), 1e-9);
    }
    @Test void actualAirSpeedReachesTwiceNormalSprintWithAndWithoutSprintKey() {
        for (boolean sprinting : new boolean[]{false, true}) {
            for (float strafe : new float[]{0, 1}) {
                double x = 0, z = 0, distancePerTick = 0;
                double inputLength = Math.hypot(strafe, 1);
                double vanillaScale = 0.02 * (sprinting ? 1.3 : 1) * 0.98 / Math.max(1, inputLength * 0.98);
                for (int tick = 0; tick < 100; tick++) {
                    var boost = FlightPhysics.horizontalBoost(x, z, strafe, 1, 0, sprinting);
                    double travelX = boost.x() + strafe * vanillaScale;
                    double travelZ = boost.z() + vanillaScale;
                    distancePerTick = Math.hypot(travelX, travelZ);
                    assertTrue(distancePerTick <= 0.56120001);
                    x = travelX * 0.91;
                    z = travelZ * 0.91;
                }
                assertEquals(5.612 * 2, distancePerTick * 20, 1e-8);
            }
        }
    }
}
