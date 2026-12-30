// Check the trusted script API with a synthetic provider on the logical server.
let qwChecked = false
ServerEvents.tick(event => {
  if (qwChecked) return
  qwChecked = true
  const api = QuestweftEvents
  const first = api.token()
  if (first === api.token() || Number(api.units(33)) !== 33) throw new Error("token or units")
  const server = event.server
  const level = server.overworld()
  const block = level.getBlock(0, 80, 0)
  block.set("minecraft:barrel")
  const source = block.entity
  if (!source) throw new Error("Missing barrel")
  const items = Item.of("minecraft:bread", 3)
  api.recordUnits(source, "weft_check:items", first, null, Item.empty, items)
  api.recordFluid(source, "weft_check:fluid", first, null, "minecraft:water", 250)
  api.transferred(source, first, items)
  console.info("WEFT_SCRIPT_PASS unbound barrel, distinct tokens and exact units")
})
let qwOrdered = false
PlayerEvents.loggedIn(event => {
  if (qwOrdered) return
  qwOrdered = true
  const server = event.server
  // Forge login listeners may still be initializing the team and player list.
  server.scheduleInTicks(20, () => reportBound(server))
})
function reportBound(server) {
  const result = Number(server.runCommand("questweft bind WeftA 0 80 0"))
  if (result !== 1) throw new Error("Bind failed: " + result)
  const source = server.overworld().getBlock(0, 80, 0).entity
  const op = QuestweftEvents.token()
  const items = Item.of("minecraft:bread", 3)
  for (let attempt = 0; attempt < 2; attempt++) {
    QuestweftEvents.recordUnits(source, "weft_check:items", op, null, Item.empty, items)
    QuestweftEvents.recordFluid(source, "weft_check:fluid", op, null, "minecraft:water", 250)
  }
  console.info("WEFT_SCRIPT_BOUND repeated a single token with 3 items and 250 mB")
}
