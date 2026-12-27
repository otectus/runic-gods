package com.otectus.runic_gods.item.ability.impl;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.item.ability.*;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import static com.otectus.runic_gods.item.ability.AbilitySupport.*;
public class DashAbility implements DivineAbility {
 public boolean execute(ServerLevel level,ServerPlayer player,ItemStack weapon,JsonObject p) {
  var start=player.position();
  var look=player.getLookAngle();
  // Looking slightly downward at a nearby mob should dash forward along the ground, not into the player's own feet.
  if(look.y<-0.15&&look.horizontalDistanceSqr()>0.01) {
   look=new net.minecraft.world.phys.Vec3(look.x,Math.max(-0.15,look.y),look.z).normalize();
  }
  var end=safeDestination(level,player,look,number(p,"distance",8,0,64));
  if(start.distanceToSqr(end)<0.25)return false;
  // Ask before striking anything: a refused dash must not have hit anyone.
  var permitted=permitTeleport(player,end);
  if(permitted==null)return false;
  end=permitted;
  var path=player.getBoundingBox().expandTowards(end.subtract(start)).inflate(0.5);
  // Compute damage from the origin, before teleporting; bound it to the actual swept line.
  for(LivingEntity target:level.getEntitiesOfClass(LivingEntity.class,path,e->canHit(player,e)&&player.hasLineOfSight(e))) {
   if(target.getBoundingBox().inflate(0.8).clip(player.getEyePosition(),end.add(0,player.getEyeHeight(),0)).isEmpty()
    &&!target.getBoundingBox().inflate(0.8).contains(start))continue;
   // Ignite only a target the hit actually reached.
   boolean struck=target.hurt(level.damageSources().playerAttack(player),(float)number(p,"damage",5,0,100));
   int seconds=(int)number(p,"fire_seconds",0,0,60);
   if(struck&&seconds>0)target.setSecondsOnFire(seconds);
  }
  player.teleportTo(end.x,end.y,end.z);
  effects(p,"self_effects",player);
  visual(level,player,weapon,VfxShape.LINE,start,end,0.8);
  impact(level,player,weapon,end,0.8);
  return true;
 }
 public String getType(){return "dash";}
}
