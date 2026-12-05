package com.otectus.runic_gods.item.ability.impl;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.item.ability.*;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import static com.otectus.runic_gods.item.ability.AbilitySupport.*;
public class SummonAbility implements DivineAbility {
 public boolean execute(ServerLevel level,ServerPlayer player,ItemStack weapon,JsonObject p) {
  var id=ResourceLocation.tryParse(text(p,"entity_type","minecraft:vex"));
  if(id==null||!BuiltInRegistries.ENTITY_TYPE.containsKey(id))return false;
  var type=BuiltInRegistries.ENTITY_TYPE.get(id);
  int count=(int)number(p,"count",3,1,8),ttl=(int)number(p,"lifetime_ticks",600,1,2400);
  double spread=number(p,"spread",3,0,16);
  int existing=level.getEntitiesOfClass(Mob.class,player.getBoundingBox().inflate(64),
   e->WeaponSummons.ownedBy(e,player.getUUID())).size();
  count=Math.min(count,8-existing);int spawned=0;
  for(int i=0;i<count;i++) {
   var entity=type.create(level);if(!(entity instanceof Mob mob)){if(entity!=null)entity.discard();continue;}
   double angle=(i*2*Math.PI)/Math.max(1,count);
   mob.moveTo(player.getX()+Math.cos(angle)*spread,player.getY()+1,player.getZ()+Math.sin(angle)*spread,player.getYRot(),0);
   if(!level.hasChunkAt(mob.blockPosition())||!level.getWorldBorder().isWithinBounds(mob.getBoundingBox())
     ||!level.noCollision(mob)) {mob.discard();continue;}
   WeaponSummons.mark(mob,player,ttl);
   if(level.addFreshEntity(mob)) {
    spawned++;
    visual(level,player,weapon,"guardian",com.otectus.runic_gods.vfx.VfxEvent.SUMMON,
      VfxShape.POINT,mob.position(),mob.position(),0.65);
   }
  }
  if(spawned==0)return false;
  effects(p,"self_effects",player);
  visual(level,player,weapon,VfxShape.GRID,player.position(),player.position(),spread);
  return true;
 }
 public String getType(){return "summon";}
}
