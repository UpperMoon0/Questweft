# Integration development

Use a JDK 21 installation and run `./gradlew build publishToMavenLocal`. Integrations consume `dev.nstut.questweft:questweft-neoforge-1.21.1:0.0.1` as a binary. For local development set `-PquestweftMaven=file://$HOME/.m2/repository` on the downstream build. The default NsTut origin requires a separately admitted publication.

Register the following in common setup using `event.enqueueWork`. Use a unique namespace and supply the translation key `ftbquests.task.example.lit` and corresponding field labels.

```java
Metrics.register("example:lit", "minecraft:block/furnace_front", (target, filter) -> {
    var state = target.getBlockState();
    if (!filter.isEmpty() || !state.hasProperty(BlockStateProperties.LIT)) return -1;
    return state.getValue(BlockStateProperties.LIT) ? 1 : 0;
});
```

Import Metrics and Processing from `dev.nstut.questweft.api`. Read a server snapshot without side effects, loading chunks or retaining the target. Use -1 for unavailable information. An observed zero is meaningful.

Use `Processing.register("example:pressed", "minecraft:item/iron_ingot")` for an operation counter. After the server commits a recipe, call `Processing.record(machine, "example:pressed", operation, recipeId, input, output)`. Send one event per completed operation and use the same operation object if several callbacks report that operation in the same tick. Use empty stacks for ambiguous inputs or outputs. The editor accepts optional exact recipe, input and output IDs and a count. Cross-tick retries require deduplication in the producer. Keep simulations, partial operations and transfers out of this API.

This preview API may change before release. Test both a dedicated server and a client with your integration, then test the core without it.
