package com.blockninja.counterclockwise.mixin.create.turntable;

import com.blockninja.counterclockwise.ships.TurntableUtil;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.turntable.TurntableBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KineticBlockEntity.class)
public class MixinKineticBlockEntity {

    @Inject(
            method = "tick",
            at = @At("HEAD"),
            remap = false
    )
    private void tick(CallbackInfo ci) {
        if (!((Object) this instanceof TurntableBlockEntity self)) return;

        if (self.getLevel().isClientSide) return;

        TurntableUtil.INSTANCE.processTurntable(self);

    }


}
