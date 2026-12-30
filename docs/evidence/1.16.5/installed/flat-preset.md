# Native flat-world seed for the Forge 1.16.5 checks

A complete JSON preset still produced `Not a registry ops` with the pinned server. Passing the layer list fixed the missing-key errors but left this registry error. The [original installed run](initial.txt) also shows Minecraft's empty-preset fallback. This concerns world creation, before Questweft reads the chapters.

## Upstream path

These bytecode offsets refer to Forge 36.2.42 for Minecraft 1.16.5, using the official names supplied by ForgeGradle 6.0.54. Use `javap -p -c -classpath "$MAPPED_FORGE" CLASS_NAME` on the matching mapped development JAR.

* `net.minecraft.world.gen.settings.DimensionGeneratorSettings.create(DynamicRegistries, Properties)` builds a Dynamic with JsonOps.INSTANCE at 459–464. It invokes FlatGenerationSettings.CODEC at 486–491. The call to resultOrPartial at 509 logs the parsing failure. The orElseGet call at 519 supplies a fallback.
* `net.minecraft.world.gen.FlatGenerationSettings` requests the biome registry with RegistryLookupCodec.create at offsets 1–4 of the codec builder.
* `net.minecraft.util.registry.RegistryLookupCodec.decode` checks for WorldSettingsImport at offset 1. If the dynamic operations lack registry support, execution reaches the error string at offset 19. JSON layer keys cannot supply those operations.

## Fresh test worlds only

The [standard-library helper](../../../../tools/forge-1.16.5/flat.py) writes a gzip-compressed level.dat with native 1.16.5 data version 2586 and storage version 19133. It sets an overworld plains biome, one bedrock layer, two dirt layers and one grass layer. It includes the Nether and End noise settings. The generator is stored with the world, so server.properties can retain `level-type=default` without a JSON generator preset. The server loads WorldGenSettings through the normal saved-world path in `net.minecraft.world.storage.SaveFormat.readWorldGenSettings`.

Use a new disposable directory with the matching seed. Never run this against an existing game. The helper refuses a second initialization or a world with existing terrain or a session lock. It generates no player data, chunks, gameplay progress or claim records.

```sh
python3 -B tools/forge-1.16.5/flat.py "$NEW_SERVER/world" 1048576
```

The Python runners call `seed_world` directly and `verify_world` after shutdown. The latter decodes the resulting level.dat and checks the version, seed, actual flat generator, biome, layers and vanilla dimension keys. It accepts additional mod dimensions. Restrict this reader to trusted fixture outputs.
