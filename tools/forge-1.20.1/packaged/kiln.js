// One closed fixture furnace. No automation can push items into its result slot.
ServerEvents.recipes(event => {
  event.smelting("minecraft:flint", "minecraft:gravel").cookingTime(40).id("weft_check:kiln")
})
let kilnStarted = false
PlayerEvents.loggedIn(event => {
  if (kilnStarted) return
  kilnStarted = true
  const server = event.server
  server.scheduleInTicks(50, () => {
    const block = server.overworld().getBlock(1, 80, 0)
    block.set("minecraft:furnace")
    const input = Item.of("minecraft:gravel")
    if (Number(server.runCommand("item replace block 1 80 0 container.0 with minecraft:gravel")) !== 1)
      throw new Error("Missing kiln input")
    if (Number(server.runCommand("item replace block 1 80 0 container.1 with minecraft:coal")) !== 1)
      throw new Error("Missing kiln fuel")
    server.scheduleInTicks(100, () => {
      const output = Item.of("minecraft:flint")
      const proof = server.runCommand('execute unless data block 1 80 0 Items[{Slot:0b}] if data block 1 80 0 Items[{Slot:2b,id:"minecraft:flint",Count:1b}]')
      if (Number(proof) !== 1) throw new Error("Kiln did not consume gravel and produce one flint")
      // The bridge login callback replaces the link set. Add this furnace after that bind.
      if (Number(server.runCommand("questweft add WeftA 1 80 0")) !== 1) throw new Error("Kiln not linked")
      const source = server.overworld().getBlock(1, 80, 0).entity
      if (!source) throw new Error("Missing live furnace")
      const op = QuestweftEvents.token()
      for (let i = 0; i < 2; i++) {
        QuestweftEvents.recordUnits(source, "weft_check:items", op, "weft_check:kiln", input, output)
      }
      console.info("WEFT_KILN gravel consumed, one flint, same operation reported twice")
    })
  })
})
