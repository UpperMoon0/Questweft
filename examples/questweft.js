// Optional KubeJS startup script. Install only with Questweft present.
// Use real block entities, Java transaction tokens and final stacks from a trusted server callback.
(function () {
    var name = 'dev.nstut.questweft.api.ResourceEvents'
    var api = typeof Java !== 'undefined' && typeof Java.loadClass === 'function'
        ? Java.loadClass(name) : java(name)
    function units(n) {
        if (typeof n !== 'number' || !(n >= 0 && n <= 9007199254740991) || Math.floor(n) !== n) {
            throw new Error('Questweft requires an exact nonnegative integer')
        }
        return n
    }
    global.questweft = {
        produced: function (source, token, recipe, input, result) {
            api.produced(source, token, recipe, input, result)
        },
        fluidProduced: function (source, token, recipe, fluid, amount) {
            api.fluidProduced(source, token, recipe, fluid, units(amount))
        },
        generated: function (source, token, amount) {
            api.generated(source, token, units(amount))
        },
        consumed: function (source, token, amount) {
            api.consumed(source, token, units(amount))
        },
        converted: function (source, token, useful, supplied) {
            api.converted(source, token, units(useful), units(supplied))
        },
        transferred: function (source, token, stack) {
            api.transferred(source, token, stack)
        },
        delivered: function (source, token, stack) {
            api.delivered(source, token, stack)
        }
    }
})()
