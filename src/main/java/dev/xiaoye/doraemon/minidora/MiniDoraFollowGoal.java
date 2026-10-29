package dev.xiaoye.doraemon.minidora;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Native walking is the primary movement. Teleport only after a distant, sustained failure to catch up. */
public final class MiniDoraFollowGoal extends Goal {
    private final MiniDoraEntity robot;
    private int scan,repath,stuck,teleportCooldown;
    private Vec3 progress;
    private ItemEntity target;
    private boolean full;
    private int failedTarget,targetStuck;
    private UUID progressTarget;
    private Vec3 targetProgress;
    private final Map<UUID,Integer> blocked=new HashMap<>();
    public MiniDoraFollowGoal(MiniDoraEntity robot){this.robot=robot;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
    @Override public boolean canUse(){var r=robot.record();var owner=robot.owner();return r!=null&&!r.shutdown&&owner!=null&&owner.isAlive()&&!owner.isSpectator()&&!owner.hasDisconnected()&&owner.level()==robot.level();}
    @Override public boolean canContinueToUse(){return canUse();}
    @Override public boolean requiresUpdateEveryTick(){return true;}
    @Override public void stop(){robot.getNavigation().stop();target=null;progress=null;}
    @Override public void tick(){
        var r=robot.record();var owner=robot.owner();if(r==null||owner==null)return;
        if(r.energy<1||!r.pickup&&robot.selectedDrop==null)target=null;
        robot.getLookControl().setLookAt(owner,35,35);if(teleportCooldown>0)teleportCooldown--;
        boolean far=r.follow&&(robot.distanceToSqr(owner)>24*24||robot.selectedDrop==null&&robot.distanceToSqr(owner)>64);
        if(++scan>=20){
            scan=0;
            if(progress!=null&&robot.position().distanceToSqr(progress)<.09&&robot.distanceToSqr(owner)>16)stuck+=20;else stuck=0;
            progress=robot.position();
            if(r.follow&&robot.distanceToSqr(owner)>=24*24&&stuck>=100&&teleportCooldown==0){
                teleportCooldown=100;if(robot.catchUp(owner)){stuck=0;target=null;return;}
            }
            target=null;full=false;blocked.values().removeIf(until->until<=robot.tickCount);
            if(!far&&r.energy>=1){
                if(robot.selectedDrop!=null&&robot.level() instanceof net.minecraft.server.level.ServerLevel world&&world.getEntity(robot.selectedDrop) instanceof ItemEntity item
                        &&robot.distanceToSqr(item)<=256&&!blocked.containsKey(item.getUUID())&&robot.legalDrop(owner,item))target=item;
                if(target==null&&r.pickup){
                    var drops=robot.level().getEntitiesOfClass(ItemEntity.class,robot.getBoundingBox().inflate(6),item->robot.distanceToSqr(item)<=36
                            &&(r.follow||item.distanceToSqr(Vec3.atCenterOf(r.stay))<=36)&&!blocked.containsKey(item.getUUID())&&robot.legalDrop(owner,item));
                    drops.sort(Comparator.comparingDouble(robot::distanceToSqr));
                    for(var item:drops)if(r.pocket.canInsertWhole(item.getItem())){target=item;break;}
                    if(target==null&&!drops.isEmpty()){full=true;if(robot.tickCount%100==0)MiniDoraItem.tell(owner,"pocket_full");}
                }
            }
        }
        if(target!=null&&!target.isRemoved()&&!far&&(r.follow||target.distanceToSqr(Vec3.atCenterOf(r.stay))<=36)&&robot.legalDrop(owner,target)){
            if(!r.pocket.canInsertWhole(target.getItem())){robot.task="full";target=null;robot.getNavigation().stop();return;}
            if(!target.getUUID().equals(progressTarget)){progressTarget=target.getUUID();targetProgress=robot.position();targetStuck=0;}
            else if(robot.tickCount%20==0){
                targetStuck=robot.position().distanceToSqr(targetProgress)<.09?targetStuck+20:0;targetProgress=robot.position();
                if(targetStuck>=100){blocked.put(target.getUUID(),robot.tickCount+100);target=null;robot.selectedDrop=null;robot.getNavigation().stop();return;}
            }
            robot.task="collecting";robot.getLookControl().setLookAt(target,40,40);
            if(robot.pick(target,owner)){robot.selectedDrop=null;target=null;robot.getNavigation().stop();return;}
            if(--repath<=0){repath=10;
                if(!robot.getNavigation().moveTo(target,1.15)){if(++failedTarget>=3){blocked.put(target.getUUID(),robot.tickCount+100);robot.selectedDrop=null;target=null;failedTarget=0;}}
                else failedTarget=0;
            }return;
        }
        if(!r.follow){
            robot.task="staying";
            if(robot.distanceToSqr(Vec3.atCenterOf(r.stay))>9){if(--repath<=0){repath=20;robot.getNavigation().moveTo(r.stay.getX()+.5,r.stay.getY(),r.stay.getZ()+.5,1);}}
            else robot.getNavigation().stop();return;
        }
        robot.task=full?"full":r.energy==0?"empty_following":"following";
        if(robot.distanceToSqr(owner)<=2.7*2.7){robot.getNavigation().stop();return;}
        if(--repath<=0){repath=10;robot.getNavigation().moveTo(owner,far?1.4:1.1);}
    }
}
