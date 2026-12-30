// Disposable workshop driver only. The test provider owns the physical transfer.
ServerEvents.loaded(event => {
  const driver = Java.loadClass("example.Check")
  driver.whenTransferred((source, accepted) => {
    const operation = QuestweftEvents.token()
    QuestweftEvents.transferred(source, operation, accepted)
    QuestweftEvents.transferred(source, operation, accepted)
  })
})
