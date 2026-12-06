package com.leandro.tectoniclayers.mixin;

import com.leandro.tectoniclayers.TLPerf;
import com.leandro.tectoniclayers.TectonicLayersMod;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.Climate.Sampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiNoiseBiomeSource.class)
public class MultiNoiseBiomeSourceMixin {
    @Inject(method = "getNoiseBiome", at = @At("HEAD"), cancellable = true)
    private void tectoniclayers$getNoiseBiome(int x, int y, int z, Sampler sampler, CallbackInfoReturnable<Holder<Biome>> cir) {
        int blockY = y << 2;
        // Optimized: classify the band once (the original looked it up twice per call).
        TectonicLayersMod.StackedBand band = TLPerf.bandClassifier().classify(blockY);
        if (band == TectonicLayersMod.StackedBand.NETHER) {
            BiomeSource nether = TectonicLayersMod.getNetherBiomeSource();
            if (nether != null && nether != (Object)this) {
                cir.setReturnValue(nether.getNoiseBiome(x, y, z, sampler));
            }
        } else if (band == TectonicLayersMod.StackedBand.END) {
            BiomeSource end = TectonicLayersMod.getEndBiomeSource();
            if (end != null && end != (Object)this) {
                cir.setReturnValue(end.getNoiseBiome(x, y, z, sampler));
            }
        }
    }
}
