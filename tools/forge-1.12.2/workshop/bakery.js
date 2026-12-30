// Legacy KubeJS. A trusted machine callback may use the same token for all facets of one commit.
var operation = QuestweftEvents.token()
if (Number(QuestweftEvents.units(1000)) !== 1000 || operation == null) throw "Invalid conversion"
if (Number(QuestweftEvents.basisPoints(3,4)) !== 7500 || String(QuestweftEvents.recipe("bakery:bread")) !== "bakery:bread") throw "Invalid script helpers"
var refused = false
try { QuestweftEvents.units(0.5) } catch (e) { refused = true }
if (!refused) throw "Fraction accepted"
print("BAKERY SCRIPT PASS")
// This fixture alone supplies a server-side callback after the chest recipe commits.
var OvenTrial = Java.type("dev.nstut.questweft.Bakery")
OvenTrial.onBake(function(source, input, output, token) {
    var id = QuestweftEvents.recipe("bakery:biscuits")
    QuestweftEvents.produced(source, token, id, input, output)
    QuestweftEvents.produced(source, token, id, input, output)
    print("BAKERY CALLBACK COMMIT")
})
