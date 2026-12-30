// Disposable workshop driver only. The test provider owns the physical transfer.
ServerEvents.loaded(event => {
  const driver = Java.loadClass("example.Check")
  driver.whenTransferred((source, accepted) => {
    const operation = QuestweftEvents.token()
    QuestweftEvents.transferred(source, operation, accepted)
    QuestweftEvents.transferred(source, operation, accepted)
  })
  driver.whenProcessed(event => {
    const token = QuestweftEvents.token()
    for (let repeat = 0; repeat < 2; repeat++) {
      workshopResults(event.machine(), token, "weftworkshop:saw", event.input(), [event.results()[0], event.results()[1]])
      QuestweftEvents.fluidProduced(event.machine(), token, "weftworkshop:saw", "minecraft:water", event.water())
      QuestweftEvents.generated(event.machine(), token, event.supplied())
      QuestweftEvents.consumed(event.machine(), token, event.supplied())
      QuestweftEvents.converted(event.machine(), token, event.useful(), event.supplied())
      QuestweftEvents.delivered(event.machine(), token, event.surrendered())
    }
  })
})
