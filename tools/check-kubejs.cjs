// Test only the script's dispatch contract. An installed Rhino/KubeJS runtime is a separate check.
const fs = require('node:fs')
const vm = require('node:vm')
const assert = require('node:assert/strict')
const source = fs.readFileSync(__dirname + '/../examples/questweft.js', 'utf8')
for (const modern of [true, false]) {
    const calls = []
    const api = {}
    const machine = {}, token = {}, stack = {}
    const cases = {
        generated: [2400], consumed: [300], converted: [62, 80],
        produced: [null, {}, stack], fluidProduced: [null, 'minecraft:water', 500],
        transferred: [stack], delivered: [stack]
    }
    for (const key of Object.keys(cases)) api[key] = (...args) => calls.push([key, ...args])
    function loadClass(name) {
        assert.equal(name, 'dev.nstut.questweft.api.ResourceEvents')
        return api
    }
    const context = {global: {}, ...(modern ? {Java: {loadClass}} : {java: loadClass})}
    vm.runInNewContext(source, context)
    const events = context.global.questweft
    for (const [key, args] of Object.entries(cases)) {
        events[key](machine, token, ...args)
        assert.deepEqual(calls.pop(), [key, machine, token, ...args])
    }
    for (const bad of [-1, 0.25, NaN, Infinity, '2', 2 ** 53]) {
        assert.throws(() => events.generated(machine, token, bad), /exact nonnegative integer/)
    }
    assert.equal(calls.length, 0)
}
console.log('Both KubeJS loader shapes passed dispatch and numeric validation')
