package com.leandro.tectoniclayers.mixin;

import com.leandro.tectoniclayers.TectonicLayersConfig;
import com.leandro.tectoniclayers.TectonicLayersMod;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Aquifer.FluidPicker;
import net.minecraft.world.level.levelgen.Aquifer.FluidStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Aquifer.class)
public interface AquiferMixin {
    @ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static FluidPicker tectoniclayers$wrapGlobalFluidPicker(FluidPicker originalPicker) {
        // Optimized: the layer settings are fixed while a chunk generates, so resolve them once per
        // aquifer instead of on every fluid lookup.
        boolean hasNetherLayer = TectonicLayersMod.hasNetherLayer();
        if (!hasNetherLayer) {
            return originalPicker::computeFluid;
        }

        int threshold = TectonicLayersMod.effectiveNetherLayerThresholdY(null);
        int netherMinY = TectonicLayersConfig.tectonicMinY();
        return (x, y, z) -> {
            FluidStatus status = originalPicker.computeFluid(x, y, z);
            if (y <= threshold && y >= netherMinY) {
                BlockState state = status.at(y);
                if (state != null && state.is(Blocks.WATER)) {
                    return new FluidStatus(y, Blocks.AIR.defaultBlockState());
                }
            }

            return status;
        };
    }
}
