// priority: -10
// Disposable workshop only. Deliberately replay the callback with the same token.
WorkshopExample.afterCommit((source, token, input, output) => {
    global.questweftBatch(source, token, null, input, output)
    global.questweftBatch(source, token, null, input, output)
})
