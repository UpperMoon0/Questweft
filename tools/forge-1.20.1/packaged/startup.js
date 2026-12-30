// Only load in a disposable fixture. Register two distinct test measurements.
const QwProcessing = Java.loadClass("dev.nstut.questweft.api.Processing")
QwProcessing.registerUnits("weft_check:items", "minecraft:item/bread")
QwProcessing.registerFluid("weft_check:fluid", "minecraft:item/water_bucket")
console.info("WEFT_REGISTERED fixture types")
