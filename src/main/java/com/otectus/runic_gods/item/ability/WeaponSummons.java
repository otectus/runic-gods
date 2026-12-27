package com.otectus.runic_gods.item.ability;

import net.neoforged.neoforge.event.tick.EntityTickEvent;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.item.DivineCooldowns;
import com.otectus.runic_gods.util.PersistentData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import java.util.Comparator;
import java.util.UUID;
/** Weapon summons never attack their wielder, drop farmable loot, or outlive their lease. */
@EventBusSubscriber(modid=RunicGodsMod.MODID)
public final class WeaponSummons {
 public static final String OWNER="runic_gods_weapon_owner",EXPIRY="runic_gods_weapon_summon_expiry",TAG="runic_gods_weapon_summon";
 private WeaponSummons(){}
 public static boolean ownedBy(Mob mob,UUID owner){UUID id=PersistentData.getUUID(mob,OWNER);return mob.getTags().contains(TAG)&&id!=null&&id.equals(owner);}
 public static void mark(Mob mob,ServerPlayer player,int lifetime) {
  mob.addTag(TAG);
  mob.getPersistentData().putUUID(OWNER,player.getUUID());
  mob.getPersistentData().putLong(EXPIRY,DivineCooldowns.now(player)+lifetime);
  mob.setPersistenceRequired();
 }
 @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
  if(event.getLevel().isClientSide()||!(event.getEntity() instanceof Mob mob)||mob.getTags().contains(TAG))return;
  CompoundTag data=PersistentData.peek(mob);
  if(data==null)return;
  if(data.contains("DivineLifetime")||data.contains("runic_gods_legacy_summon_expiry")||data.hasUUID(OWNER))mob.addTag(TAG);
 }
 @SubscribeEvent public static void tick(EntityTickEvent.Post event) {
  if(!(event.getEntity() instanceof Mob mob)||mob.getTags().isEmpty()||!mob.getTags().contains(TAG)||!(mob.level() instanceof ServerLevel level))return;
  CompoundTag data=PersistentData.peek(mob);
  if(data==null)return;
  if(data.contains("DivineLifetime")) {
   // Migrate old generic summons, whose legacy relative timer had no consumer.
   data.putLong("runic_gods_legacy_summon_expiry",level.getGameTime()+Math.max(1,Math.min(2400,data.getInt("DivineLifetime"))));
   data.remove("DivineLifetime");
  }
  if(data.contains("runic_gods_legacy_summon_expiry")&&level.getGameTime()>=data.getLong("runic_gods_legacy_summon_expiry")) {
   mob.discard();return;
  }
  if(!data.hasUUID(OWNER))return;
  var owner=level.getServer().getPlayerList().getPlayer(data.getUUID(OWNER));
  if(owner==null||!owner.isAlive()||owner.level()!=level||mob.distanceToSqr(owner)>64*64
    ||DivineCooldowns.now(owner)>=data.getLong(EXPIRY)) {mob.discard();return;}
  if((mob.tickCount+mob.getId())%20!=0)return;
  var target=level.getEntitiesOfClass(LivingEntity.class,mob.getBoundingBox().inflate(16),
   e->e instanceof Enemy&&AbilitySupport.canHit(owner,e)&&mob.hasLineOfSight(e)).stream()
   .min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
  mob.setTarget(target);
 }
 @SubscribeEvent public static void target(LivingChangeTargetEvent event) {
  if(!(event.getEntity() instanceof Mob mob)||mob.getTags().isEmpty()||!mob.getTags().contains(TAG)||!(mob.level() instanceof ServerLevel level))return;
  UUID ownerId=PersistentData.getUUID(mob,OWNER);
  if(ownerId==null)return;
  var owner=level.getServer().getPlayerList().getPlayer(ownerId);
  if(event.getNewAboutToBeSetTarget()!=null&&(owner==null||!AbilitySupport.canHit(owner,event.getNewAboutToBeSetTarget())))event.setCanceled(true);
 }
 @SubscribeEvent public static void drops(LivingDropsEvent event) {
  var e=event.getEntity();
  if(!e.getTags().isEmpty()&&e.getTags().contains(TAG)&&PersistentData.hasUUID(e,OWNER))event.setCanceled(true);
 }
 @SubscribeEvent public static void xp(LivingExperienceDropEvent event) {
  var e=event.getEntity();
  if(!e.getTags().isEmpty()&&e.getTags().contains(TAG)&&PersistentData.hasUUID(e,OWNER))event.setDroppedExperience(0);
 }
}
