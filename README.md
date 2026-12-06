# Tectonic Layers Optimized

A performance-optimized build of **[Tectonic Layers](https://modrinth.com/mod/tectonic-layers) by Pepitaaf**
for NeoForge 1.21.1. The world it generates is the same as the original's; chunks just generate
about **2.4× faster**.

All credit for the mod itself goes to Pepitaaf. This is an unofficial fork, made under the original's
MIT license, and is not affiliated with or endorsed by the original author. If you run into a bug
that also happens with the original mod, please report it to the original project. Report bugs that
only happen with this build here.

## What changed

Tectonic Layers stacks the Nether below and the End above the Overworld. To do that it re-runs the
Nether and End generators for every chunk. Most of the extra time went into setup work that was
repeated for every chunk, or even for every block. This build caches that work. The generation
logic itself is unchanged:

| Hot spot in 2.0.1 | Change |
| --- | --- |
| A new `RandomState` and `NoiseBasedChunkGenerator` built for the Nether and End on every chunk | Reused per (settings, seed) / (biome source, settings). The generator constructor's side effect is re-applied on every reuse |
| Nether/End surface biome lookups running the full climate sampler for every block column | Memoized per chunk, by quart position, on the generating thread |
| `ShiftedWorldGenLevel.getHeight` scanning the whole 1168-block column for every feature (ores and similar) | Skips empty chunk sections. Same block matching as before |
| `TectonicLayersMod.bands()` rebuilding a list on every call (called for every block via the aquifer and noise filler) | Cached snapshot, rebuilt when the layout, config, server or dimension set changes |
| Band lookup per block in `NoiseChunk` / the aquifer / the biome source | Resolved once per noise chunk, then a few integer comparisons |
| Dimension-key and stack-config lookups (`ResourceKey.create`, streams) | Memoized |

The changes are applied as bytecode patches (`patcher/Patcher.java`) to the original 2.0.1 jar,
plus a small helper class (`src/.../TLPerf.java`) and three rewritten mixins. The original
methods are kept, renamed to `*$tlperfUncached` / `*$tlperfOrig`, and the new code calls them
whenever a cache misses.

## Translations

The config screen and the "Configure dimension stack" button on world creation follow the game's language. The original 2.0.1 had this text hardcoded in Spanish. Included languages: English, French, Simplified Chinese, Japanese, Korean, Russian, Portuguese (Brazil and Portugal) and Spanish. Any other language falls back to English. To add or fix a translation, edit `lang/make_lang.py` and run it.

## Benchmark

Pregenerating 441 chunks with Chunky (`/chunky center 8000 8000`, `/chunky radius 160`) on the same
seed and world, with NeoForge 21.1.268, Tectonic 3.0.28, Lithostitched 1.8.1 and Amplified Nether 1.2.16:

| Build | Time |
| --- | --- |
| Tectonic Layers 2.0.1 (two runs) | 2:23, 2:20 |
| Tectonic Layers Optimized 2.0.1-optimized.1 (two runs) | 0:58, 0:59 |

## Terrain is unchanged

The test generated the same 441 chunks twice with each build and compared the region files:

- Biomes and heightmaps were identical in every pair of runs.
- Some block-level differences appear between *any* two runs, even two runs of the original mod
  (about 236k blocks between the two original runs). These come from features that cross chunk
  borders: their result depends on which neighbouring chunk is generated first. Two optimized runs
  differ by the same amount (about 237k blocks).
- In a three-way comparison of two optimized runs and one original run, the original run was not
  the odd one out more often than either optimized run. That means the optimized build makes no
  systematic change to terrain.

## Building

Requirements: Python 3, a JDK 21+, and the Minecraft 1.21.1 / NeoForge 21.1.x libraries. The
easiest source for the libraries is a Modrinth App install that has launched a NeoForge 21.1.x
profile once.

```
python build.py --meta "%APPDATA%/ModrinthApp/meta" --neoforge 21.1.268 --tectonic path/to/tectonic-3.0.28-neoforge-21.1.jar
```

The script downloads the original `tectoniclayers-2.0.1.jar` from Modrinth, checks its SHA-1
(`33fb1884055cb6b1cf355544a0cf426c385ef27e`), patches it, compiles `src/`, and writes
`build/tectoniclayers-2.0.1-optimized.1.jar`.

## Installing

Replace `tectoniclayers-2.0.1.jar` with this jar. Do not install both, because they use the same
mod id. The dependencies are the same as the original's: Tectonic and Lithostitched are required,
and Amplified Nether is optional. The mod does not require Amplified Nether.

**First launch:** on its first start, Tectonic Layers rewrites Tectonic's `tectonic.json` to the stacked world height after Tectonic has already read it. **Restart the game once before creating a world.** Otherwise the first world can crash with `ArrayIndexOutOfBoundsException` in `ChunkAccess.getNoiseBiome`. The original mod behaves the same way.

## License

MIT, the same as the original. See [LICENSE](LICENSE). The original Tectonic Layers copyright
notice is kept in `LICENSE-tectoniclayers.txt` and inside the jar.
