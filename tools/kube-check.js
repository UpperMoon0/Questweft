// Install only in a disposable KubeJS server_scripts directory.
(function () {
    var api = QuestweftEvents
    if (api.token() === api.token() || api.units(125) != 125) throw new Error('Invalid Questweft binding')
    var rejected = false
    try { api.units(1.5) } catch (e) { rejected = true }
    if (!rejected) throw new Error('Fractional resource amount accepted')
    console.info('QUESTWEFT_KUBE_SERVER_OK')
})()
