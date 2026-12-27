package com.otectus.runic_gods.item.ability.impl;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.item.ability.*;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import java.util.Comparator;
import static com.otectus.runic_gods.item.ability.AbilitySupport.*;
public class TargetedDebuffAbility implements DivineAbility {
 public boolean execute(ServerLevel level,ServerPlayer player,ItemStack weapon,JsonObject p) {
  double range=number(p,"range",12,0,64);
  var target=level.getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(range),
    e->e instanceof Enemy&&canHit(player,e)&&e.distanceToSqr(player)<=range*range&&player.hasLineOfSight(e)).stream()
    .min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
  if(target==null)return false;
  target.hurt(level.damageSources().playerAttack(player),(float)number(p,"damage",4,0,100));
  effects(p,"effects",target,player);
  int mark=(int)number(p,"mark_duration_ticks",0,0,72000);
  if(mark>0)target.addEffect(new MobEffectInstance(MobEffects.GLOWING,mark,0,false,false),player);
  visual(level,player,weapon,VfxShape.LINE,player.getEyePosition(),target.getEyePosition(),0.5);
  impact(level,player,weapon,target.position().add(0,0.2,0),0.8);
  return true;
 }
 public String getType(){return "targeted_debuff";}
}
