**A faster build of [Tectonic Layers](https://modrinth.com/mod/tectonic-layers) by Pepitaaf.**
It generates the same world, with chunks generating about 2.4× faster.

All credit for Tectonic Layers goes to its original author, **Pepitaaf**. Please support the original
project: https://modrinth.com/mod/tectonic-layers

This is an unofficial fork, made under the original's MIT license. It is not affiliated with or
endorsed by the original author. Please report bugs that only happen with this build here, not on
the original project.

## What it does

Tectonic Layers stacks the Nether below and the End above the Overworld as one continuous world.
This build keeps that behaviour exactly as it is. It only removes repeated setup work from chunk
generation:

- The Nether and End noise generators and random state are reused instead of being rebuilt for
  every chunk.
- Nether and End surface biome lookups are memoized per chunk.
- Heightmap scans in the stacked feature placement skip empty chunk sections, instead of walking
  the whole 1168-block column for every ore or feature.
- Band and layout lookups, which used to run for every block, are cached.

## Benchmark

Chunky pregeneration of 441 chunks on the same seed, using NeoForge 21.1.268, Tectonic 3.0.28,
Lithostitched 1.8.1 and Amplified Nether 1.2.16:

| Build | Time |
| --- | --- |
| Tectonic Layers 2.0.1 | 2:23 / 2:20 |
| Tectonic Layers Optimized | 0:58 / 0:59 |

Biomes and heightmaps are identical to the original's. Block-level comparisons between runs show
the same small run-to-run variation that two runs of the original mod show, so the terrain is not
changed.

## Installing

**Replace** `tectoniclayers-2.0.1.jar` with this jar. Do not install both: they use the same mod id.
The requirements are the same as the original's: [Tectonic](https://modrinth.com/mod/tectonic) and
[Lithostitched](https://modrinth.com/mod/lithostitched) are required, and
[Amplified Nether](https://modrinth.com/mod/amplified-nether) is optional.

**First launch:** on its first start, Tectonic Layers rewrites Tectonic's `tectonic.json` to the stacked world height after Tectonic has already read it. **Restart the game once before creating a world.** Otherwise the first world can crash with `ArrayIndexOutOfBoundsException` in `ChunkAccess.getNoiseBiome`. The original mod behaves the same way.

Source code and build script: https://github.com/LukeC-C/Tectonic-Layers-Optimized
