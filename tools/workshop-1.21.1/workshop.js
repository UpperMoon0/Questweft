// Optional kubejs/server_scripts/workshop.js. Reloading this script awards nothing.
ServerEvents.loaded(event => {
  const api = QuestweftEvents
  const duration = api.ticks(2)
  if (duration !== 40 || api.units(250) !== 250 || api.token() == null) throw Error("Unexpected workshop units")
  console.info("WORKSHOP_KUBE ticks=" + duration + " mB=" + api.units(250))
})

// Call only from a trusted post-commit callback. Keep one token per server-tick operation.
function workshopResults(machine, token, recipe, input, outputs) {
  QuestweftEvents.producedBatch(machine, token, recipe, input, outputs)
}
