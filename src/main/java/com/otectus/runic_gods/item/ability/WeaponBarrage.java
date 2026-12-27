package com.otectus.runic_gods.item.ability;

import net.neoforged.neoforge.event.tick.ServerTickEvent;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import java.util.*;
/** One bounded, committed target per caster. No world searches or forced chunks. */
@EventBusSubscriber(modid=RunicGodsMod.MODID)
public final class WeaponBarrage {
 private static final Map<UUID,Burst> ACTIVE=new HashMap<>();
 private static final class Burst {
  final ServerPlayer owner; final LivingEntity target; final ItemStack weapon;
  final float damage; final double rangeSquared;
  int hits; int occludedTicks; long nextTick;
  Burst(ServerPlayer owner,LivingEntity target,ItemStack weapon,int hits,float damage,double range) {
   this.owner=owner;this.target=target;this.weapon=weapon.copy();this.hits=hits;this.damage=damage;this.rangeSquared=range*range;
   nextTick=owner.level().getGameTime()+1;
  }
 }
 public static boolean schedule(ServerPlayer owner,LivingEntity target,ItemStack weapon,int hits,float damage,double range) {
  if(ACTIVE.size()>=128||ACTIVE.containsKey(owner.getUUID()))return false;
  ACTIVE.put(owner.getUUID(),new Burst(owner,target,weapon,hits,damage,range));return true;
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
  var iterator=ACTIVE.values().iterator();
  while(iterator.hasNext()) {
   Burst burst=iterator.next(); ServerPlayer owner=burst.owner; LivingEntity target=burst.target;
   if(!owner.isAlive()||owner.isRemoved()||!target.isAlive()||target.isRemoved()||owner.level()!=target.level()
     ||owner.distanceToSqr(target)>burst.rangeSquared) {iterator.remove();continue;}
   long now=owner.level().getGameTime();if(now<burst.nextTick)continue;
   if(owner.hasLineOfSight(target)&&AbilitySupport.canHit(owner,target)) {
    burst.occludedTicks=0;
    boolean hit=target.hurt(owner.damageSources().playerAttack(owner),burst.damage);
    AbilitySupport.visual(owner.serverLevel(),owner,burst.weapon,VfxShape.LINE,owner.getEyePosition(),target.getEyePosition(),0.4);
    if(hit)AbilitySupport.impact(owner.serverLevel(),owner,burst.weapon,target.getEyePosition(),0.65);
    if(--burst.hits<=0)iterator.remove();else burst.nextTick=now+10;
   } else {
    if(++burst.occludedTicks>=3)iterator.remove();else burst.nextTick=now+10;
   }
  }
 }
 @SubscribeEvent public static void stop(ServerStoppedEvent event){ACTIVE.clear();}
}
