# Production and resource contracts

## Make twelve iron ingots in a minute

On Minecraft 1.20.1 or later, add **Items manufactured** to an FTB quest. Choose linked machines, set input to `minecraft:raw_iron`, output to `minecraft:iron_ingot`, units per batch to 12 and the rolling window to 1,200 ticks. Leave the recipe blank. See the [task fragment](../examples/furnace.snbt). Generate unique IDs when importing. On older versions use `minecraft:iron_ore` for the input.

Link at least three ordinary furnaces to the team, then supply fuel and ore. Each smelt credits the output count. At 20 TPS a normal furnace takes ten seconds per smelt. Three furnaces leave room to stagger starts. Hover over the task to check its filters. If progress falls, older batches have left the trailing minute. A window setting of zero keeps the total indefinitely.

The built-in hook requires a consumed input and positive output growth at the furnace's smelting step. On 1.12.2 there is no recipe ID in this path, so leave that filter blank. The newer paths capture the recipe ID at completion. Manually adding ingots, removing them or cycling them between inventories cannot fire this hook. A modified furnace with its own processing loop needs its own adapter.

On Forge 1.20.1 choose **Recipe ingredients consumed** (`ingredient_consumed`) to count raw iron used instead. Set the input to `minecraft:raw_iron` and the output to `minecraft:iron_ingot`. A finished smelt credits one raw iron. Fuel, failed operations and inventory transfers earn nothing. Java providers can report the actual input spent and output made with `ResourceEvents.ingredientConsumed(source, token, recipe, consumed, output)`.

## Move 64 loaves through a hopper

Add **Items transferred (gross)**, set output to `minecraft:bread`, units per batch to 64, batches to 1 and the window to 0. Bind the **hopper**. Put bread into it and point it into a barrel. When the barrel fills, progress stops. Free a slot and progress resumes. See the [task fragment](../examples/hopper.snbt).

The hook measures a successful push with exactly one matching item leaving a hopper block. Pulls, manual extraction, unsuccessful offers and ambiguous multi-slot changes give no credit. A hopper minecart or modded pipe needs its own provider. Leave recipe and input blank. Do not publish the same push through a script. A loop can move the same loaf multiple times. For an order that must permanently remove goods, use a verified delivery provider or FTB Quests' consumable item task. For baking, use item production.

## Maintain a rate

For 100 ingots per minute over five minutes set count to 100, batches to 1, window to 1200 and sustain to 6000. Leave consecutive intervals off. The [sustained rate guide](sustained.md) explains the one-point activity marker, expiry and persistence.

## Choose a measurement

| Task ID under `questweft` | Unit | Evidence required |
|---|---|---|
| `item_production` | Items | Furnace completion or a provider's actual result stack |
| `fluid_production` | mB | Provider's completed fluid output and fluid ID |
| `energy_generation` | FE | Provider's energy created |
| `energy_consumption` | FE | Provider's energy spent doing work |
| `item_throughput` | Items | Amount accepted during a transfer, including recirculation |
| `item_delivery` | Items | Amount permanently surrendered or consumed by the order |
| `efficiency` | Basis points | Highest useful-to-supplied FE ratio for one completed conversion |

**Check provider support before shipping a pack.** Furnaces provide item production and vanilla hopper blocks provide item throughput. The other five controls need an installed provider that calls the corresponding API. Integration-specific tasks have independent counters. Inventory and power capabilities expose stored amounts and cannot establish what created or spent them.

For 85% efficiency enter 8500. A conversion with 17 useful FE from 20 supplied FE qualifies. Two 50% conversions still show 5000. Efficiency has no batch or window controls. Other tasks use the [contract rules](contracts.md) with quantities in place of operations. Throughput rewards can be farmed by circulating resources. Use [Hand in items](orders.md) for player payments. The `item_delivery` task accepts provider events for deliveries the provider has already verified.

## Connect a machine

Use `dev.nstut.questweft.api.ResourceEvents` on the logical server thread. Call the matching method after the transaction is irreversible. The source must be a loaded, attributable block entity. Use one identity token per transaction and resource line. Duplicate reports must reuse the same object within a server tick. Different evidence types have separate counters. The caller must prevent later retries and reject simulations, client predictions, canceled jobs and returned leftovers.

```java
ResourceEvents.produced(machine, token, recipeId, ingredient, actualResult);
ResourceEvents.fluidProduced(machine, token, recipeId, "minecraft:water", producedMb);
ResourceEvents.generated(machine, token, generatedFe);
ResourceEvents.consumed(machine, token, spentFe);
ResourceEvents.converted(machine, token, usefulFe, suppliedFe);
ResourceEvents.transferred(machine, token, acceptedStack);
ResourceEvents.delivered(machine, token, surrenderedStack);
```

These are independent examples. Emit only the evidence the machine can prove. A recipe ID may be null, in which case recipe-filtered tasks cannot match. Pass an empty input stack if the input is unknown. Registered item IDs compare by item type. A fluid filter compares the exact provider string. Use positive integer quantities. Efficiency rounds down and rejects supplied energy less than one or useful energy outside the supplied range. Do not emit duplicate production for vanilla furnaces.

## Optional KubeJS binding

When KubeJS is installed, use `QuestweftEvents` from a trusted server completion handler. On 1.12.2 the legacy binding event has no server script filter. Only call the bridge on the logical server. The core loads without KubeJS. No startup script or Java class lookup is required.

```js
// The machine just committed one conversion using 1,000 FE.
var operation = QuestweftEvents.token()
QuestweftEvents.converted(machine, operation, 850, 1000)
QuestweftEvents.consumed(machine, operation, 1000)
```

Use the same operation object for every notification about this transaction during the tick. Creating a new token on a retry defeats duplicate detection. For a new transaction, create another token. Use the actual block entity, registry identifier and Minecraft stacks expected by the Java API. Pass amounts as nonnegative safe integers. Never trust a packet from a client to declare production.

On Forge 1.20.1 and NeoForge 1.21.1 and 26.1.2 the binding also offers `ticks` for whole seconds, `producedBatch` for an array of actual result stacks, and `itemOutput` and `fluidOutput` for registered output tasks. Use positive quantities and one stable token for callbacks about the same completion. A job reports exactly one unit. The [1.21.1](../tools/workshop-1.21.1/workshop.js) and [26.1.2](../tools/workshop-26.1.2/workshop.js) server scripts show the conversion and a post-commit helper. Installing a script alone produces no events.

The binding exposes `produced`, `fluidProduced`, `generated`, `consumed`, `converted`, `transferred` and `delivered` with the same parameter order as ResourceEvents. The [smoke test](../tools/kube-check.js) checks binding discovery, identity and amount validation on modern server scripts. For 1.12.2, place the file directly in the kubejs directory and replace console.info with log.info. Remove it after testing. A passing smoke test does not prove that a pack script observes the right operation.

### Older startup bridge

Copy [questweft.js](../examples/questweft.js) into `kubejs/startup_scripts` and restart. This opt-in script defines `global.questweft`. It assumes the core is installed and the pack permits Java class access. No script is required for the furnace. The bridge follows the `java()` binding on KubeJS branch 1605 and `Java.loadClass` on branches 2001, 2101 and 2601. It has no 1.12.2 target.

For a custom server machine that has already committed a conversion, call the helper from its completion callback.

```js
global.questweft.converted(machine, transaction, 850, 1000)
global.questweft.consumed(machine, transaction, 1000)
```

Pass the actual Minecraft block entity and a stable Java transaction object. The script forwards all seven event methods above. JavaScript numeric amounts must be safe integers. The bridge registers no listeners and never reads inventory changes. Avoid invoking it from player packets or untrusted input. Remove the startup script when removing Questweft. Run `node tools/check-kubejs.cjs` to check dispatch and validation. Choose one bridge per operation to avoid duplicate reports.
