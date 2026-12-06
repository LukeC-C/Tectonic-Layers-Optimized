package com.leandro.tectoniclayers.mixin;

import com.leandro.tectoniclayers.TLPerf;
import com.leandro.tectoniclayers.TectonicLayersMod;
import com.leandro.tectoniclayers.worldgen.LayeredGeneratorData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseChunk.BlockStateFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NoiseChunk.class)
public class NoiseChunkMixin {
    @Mutable
    @Shadow
    private Aquifer aquifer;
    @Mutable
    @Shadow
    private BlockStateFiller blockStateRule;

    @Inject(method = "<init>*", at = @At("RETURN"))
    private void onInit(CallbackInfo ci) {
        BlockStateFiller originalRule = this.blockStateRule;
        // Optimized: resolve the band layout once per NoiseChunk instead of once per block.
        TLPerf.BandClassifier bands = TLPerf.bandClassifier();
        this.blockStateRule = context -> {
            BlockState state = originalRule.calculate(context);
            int y = context.blockY();
            TectonicLayersMod.StackedBand band = bands.classify(y);
            if (state == null) {
                if (band == TectonicLayersMod.StackedBand.NETHER) {
                    return LayeredGeneratorData.CURRENT_NETHER_DEFAULT_BLOCK.get();
                } else {
                    return band == TectonicLayersMod.StackedBand.END ? LayeredGeneratorData.CURRENT_END_DEFAULT_BLOCK.get() : null;
                }
            } else if (band == TectonicLayersMod.StackedBand.NETHER && isOverworldBaseStone(state)) {
                BlockState netherDefault = LayeredGeneratorData.CURRENT_NETHER_DEFAULT_BLOCK.get();
                return netherDefault != null ? netherDefault : state;
            } else if (band == TectonicLayersMod.StackedBand.END && isOverworldBaseStone(state)) {
                BlockState endDefault = LayeredGeneratorData.CURRENT_END_DEFAULT_BLOCK.get();
                return endDefault != null ? endDefault : state;
            } else {
                return state;
            }
        };
    }

    private static boolean isOverworldBaseStone(BlockState state) {
        return state.is(Blocks.STONE)
            || state.is(Blocks.DEEPSLATE)
            || state.is(Blocks.TUFF)
            || state.is(Blocks.GRANITE)
            || state.is(Blocks.DIORITE)
            || state.is(Blocks.ANDESITE)
            || state.is(Blocks.CALCITE)
            || state.is(Blocks.DRIPSTONE_BLOCK);
    }
}
