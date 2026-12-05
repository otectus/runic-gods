package com.otectus.runic_gods.item.ability.impl;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.item.ability.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import java.util.Comparator;
import static com.otectus.runic_gods.item.ability.AbilitySupport.*;
public class ProjectileBarrageAbility implements DivineAbility {
 public boolean execute(ServerLevel level,ServerPlayer player,ItemStack weapon,JsonObject p) {
  double range=number(p,"target_range",16,0,64);
  boolean hostile=flag(p,"requires_hostile",true);
  var target=level.getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(range),
    e->canHit(player,e)&&(!hostile||e instanceof Monster)&&e.distanceToSqr(player)<=range*range&&player.hasLineOfSight(e))
    .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
  if(target==null)return false;
  // Separate server ticks respect hurt immunity; the old loop only dealt its first hit.
  if(!WeaponBarrage.schedule(player,target,weapon,(int)number(p,"hit_count",5,1,8),
    (float)number(p,"damage_per_hit",3,0,100),range))return false;
  effects(p,"self_effects",player,player);
  return true;
 }
 public String getType(){return "projectile_barrage";}
}
