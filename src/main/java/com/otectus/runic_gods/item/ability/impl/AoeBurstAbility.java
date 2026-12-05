package com.otectus.runic_gods.item.ability.impl;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.item.ability.*;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import static com.otectus.runic_gods.item.ability.AbilitySupport.*;
public class AoeBurstAbility implements DivineAbility {
 public boolean execute(ServerLevel level,ServerPlayer player,ItemStack weapon,JsonObject p) {
  double radius=number(p,"radius",5,0,32);
  float damage=(float)number(p,"damage",6,0,100);
  double knockback=number(p,"knockback",1.5,0,4);
  for(LivingEntity target:level.getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(radius),
    e->canHit(player,e)&&e.distanceToSqr(player)<=radius*radius&&player.hasLineOfSight(e))) {
   target.hurt(level.damageSources().playerAttack(player),damage);
   var direction=target.position().subtract(player.position()).normalize().scale(knockback);
   target.setDeltaMovement(target.getDeltaMovement().add(direction.x,0.3,direction.z));
   target.hurtMarked=true;
   effects(p,"effects",target,player);
  }
  effects(p,"self_effects",player,player);
  visual(level,player,weapon,VfxShape.RING,player.position(),player.position(),radius);
  if(p.has("sound")) {
   var id=ResourceLocation.tryParse(text(p,"sound",""));
   var sound=id==null?null:BuiltInRegistries.SOUND_EVENT.get(id);
   if(sound!=null)level.playSound(null,player.blockPosition(),sound,SoundSource.PLAYERS,1,1);
  }
  return true;
 }
 public String getType(){return "aoe_burst";}
}
