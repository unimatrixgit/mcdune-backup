package com.dunerealms.desert.client;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="xaero.hud.minimap.radar.state.RadarList",remap=false)
abstract class RadarMixin {
    @Inject(method="add(Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true,remap=false)
    private void hideFremen(Entity entity,CallbackInfoReturnable<Boolean> callback){
        if(RadarClient.hidden(entity.getUUID()))callback.setReturnValue(false);
    }
}
