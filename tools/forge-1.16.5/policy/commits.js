// KubeJS 1605 server_scripts. Invoke only from a trusted callback after a real batch completes.
(function () {
    var api = QuestweftEvents
    global.questweftBatch = function (source, token, recipeId, input, output) {
        api.record(source, 'policy_example:batch', token, recipeId, input, output)
    }
    var token = api.token()
    if (token === api.token() || api.units(50) != 50) throw new Error('Bad operation or unit')
    var rejected = false
    try { api.units(0.5) } catch (e) { rejected = true }
    if (!rejected) throw new Error('Fractional quantity accepted')
    // Smoke check dispatch with no source. No real batch is credited.
    global.questweftBatch(null, token, null, null, null)
    console.info('POLICY_SCRIPT_OK')
})()
