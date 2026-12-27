package com.otectus.runic_gods.item.ability.impl;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.item.ability.*;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import static com.otectus.runic_gods.item.ability.AbilitySupport.*;
public class TeleportAbility implements DivineAbility {
 public boolean execute(ServerLevel level,ServerPlayer player,ItemStack weapon,JsonObject p) {
  var start=player.position();
  var end=safeDestination(level,player,player.getLookAngle(),number(p,"max_distance",16,0,64));
  if(start.distanceToSqr(end)<0.25)return false;
  if(!teleport(player,end))return false;
  var arrived=player.position();
  double radius=number(p,"arrival_radius",3,0,32);
  for(LivingEntity target:level.getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(radius),
    e->canHit(player,e)&&e.distanceToSqr(arrived)<=radius*radius&&player.hasLineOfSight(e))) {
   target.hurt(level.damageSources().playerAttack(player),(float)number(p,"arrival_damage",4,0,100));
   effects(p,"arrival_effects",target,player);
  }
  effects(p,"self_effects",player,player);
  visual(level,player,weapon,VfxShape.LINE,start,arrived,radius);
  // Anchor the arrival to the accepted teleport, including a destination adjusted by another mod.
  impact(level,player,weapon,arrived,radius);
  return true;
 }
 public String getType(){return "teleport";}
}
