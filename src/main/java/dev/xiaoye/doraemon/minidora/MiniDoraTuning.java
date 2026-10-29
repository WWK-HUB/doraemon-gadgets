package dev.xiaoye.doraemon.minidora;

/** First-version balancing. Identity, pocket size, energy capacity and deployment cap are fixed. */
public final class MiniDoraTuning {
    public static final int CAPACITY=1000, POCKET_SIZE=27, DEPLOY_LIMIT=3;
    public static final int PICKUP_COST=1, LIGHT_COST=1, RADAR_COST=10, CANNON_COST=25, CHARGE=250;
    public static final int WORK_INTERVAL=20, RADAR_COOLDOWN=40, CANNON_COOLDOWN=40;
    public static final double PICKUP_RADIUS=6, LIGHT_RADIUS=6, RADAR_RADIUS=16, CANNON_RADIUS=4, CATCHUP_DISTANCE=24;
    private MiniDoraTuning(){}
}
