package com.blockninja.counterclockwise.mixin.lever_drugs;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.util.VectorConversionsMCKt;
import prime.analogleverdrag.util.ReachUtil;

@Mixin(ReachUtil.class)
public class MixinReachUtil {
    @WrapOperation(
            method = "distanceToBlockAabbSqr",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getEyePosition()Lnet/minecraft/world/phys/Vec3;")
    )
    private static Vec3 injectDist(Player instance, Operation<Vec3> original, @Local(argsOnly = true) BlockPos pos) {
        Vec3 originalEyes = original.call(instance);
        Ship ship = VSGameUtilsKt.getShipManagingPos(instance.level(), pos);
        if (ship != null) {
            Vector3d newEyes = ship.getTransform().getWorldToShip().transformPosition(
                    VectorConversionsMCKt.toJOML(originalEyes)
            );
            return VectorConversionsMCKt.toMinecraft(newEyes);
        }
        return originalEyes;
    }
}
