# Forge 1.16.5 metric policies and operation hooks

The [example provider](../../../../tools/forge-1.16.5/policy/Example.java) registers a furnace detector and an operation counter through public APIs. It is a separate MIT 0.0.1 mod compiled against the packaged Questweft jar. Its detector counts furnace block entities on the selected targets. With the grouping field set to `pairs`, only an even total can pass. This is a count of machines, not evidence of their output.

## Provider contract

Register once in `FMLCommonSetupEvent.enqueueWork` on both sides. The new overload of `Metrics.register` accepts the same ID, icon, probe and identity resolver, plus a stateless `Metrics.Policy`. Existing overloads, saved task fields and packet layouts are unchanged. No existing overload is deprecated. Providers using the new overload need the updated core on both sides even though the preview version is unchanged.

* On the server thread, return a nonnegative snapshot in a documented integral base unit. Resolve one shared object by identity for all endpoints of the same network or multiblock. Return null for an unavailable identity. Do not retain references to unloaded machines or force chunk loads. Return a fresh identity after replacement or network rebuild. Use `Metrics.absent` and `Metrics.unavailable` to explain an offline network, invalid structure or rejected filter.
* Scope, permissions and aggregation precede the additional condition. A policy cannot approve an unavailable sample or bypass a failed threshold. `accepts` tests the aggregate. Returning false gives zero credit for that reading, including when a maximum or exact-zero comparison would otherwise pass. The configured grace policy still applies to consecutive holds.
* `interval` sets instantaneous polling from 1 to 20 ticks and defaults to 20. A sustained objective always polls every tick. Subscriptions and cached readings remain server-local. No additional permanent world scan is created.
* `filterLabel` localizes the existing filter field. `problem` returns an error translation key or an empty string for valid input. Keep validation free of side effects and world access. Use `EditorRules.register` for a native item, block or fluid picker. Unregistered custom probes can use the text field as in the example. `quantity` formats units in the preview and live tooltip. `formatProgress` formats the instant bar and its maximum. Both default to existing rendering. Holds retain the native time display. Provide language keys on the client.
* `Processing.register` declares a separate operation objective. Only after a completed operation should a trusted integration call `Processing.record` or the server script's `QuestweftEvents.record`. Use one token object across all reports for that operation within one server tick. The source must be a valid team-owned machine. The ledger rejects duplicate reports for the same metric and token and refuses attribution to another team. Producers must deduplicate later retries. Gross transfers, recipe matches and simulations are not proof of production.
* The [KubeJS script](../../../../tools/forge-1.16.5/policy/commits.js) installs `global.questweftBatch`. Pass the source block entity, a shared token, recipe ID and final Java stacks from a trusted completion callback. The smoke check sends a null source to exercise binding dispatch without manufacturing credit. Installing the script alone cannot observe a machine.

## Reproduce

Use Java 8, an empty [author server template](../../../../tools/forge-1.16.5/author/README.md) and its generated client.json. The latter supplies only dependency jars for independent compilation. Start at repository root with loopback port 25720 free. Use the pinned KubeJS 1605.3.19-build.299 (CurseForge file 3647098) and Rhino 1605.1.5-build.75 (file 3525704).

~~~sh
python3 tools/forge-1.16.5/policy/run.py "$template" "$client_json" \
  forge-1.16.5/build/libs/questweft-forge-1.16.5-0.0.1.jar \
  "$kubejs" "$rhino" "$JAVA8" "$new_results_directory"
~~~

The runner builds the separate provider, starts fresh offline Forge 36.2.42 dedicated servers with all four adapters, then requests a flush and clean shutdown. The first server has neither optional script jar. The second loads both. Keep the generated example and its server probes out of release packs.

## Observed results

[Server markers and SHA-256 hashes](results.txt) record both successful boots using the policy implementation and the four previously built adapter jars from the author template. This checkpoint predates the separate compound picker and job filter UI changes. The Java probe registered both task types, created the metric via FTB, read the grouping and threshold draft, checked the 5-tick interval, verified the progress formatter at 2x and 4x and checked the policy's even-count and invalid grouping rules. A 1,200-tick hold switched polling to every tick. Only the second boot produced the script success marker. Both acknowledged save and shutdown.

This checks provider registration, configuration reads and loader dispatch. It does not test player interaction with the custom field, attribute production to a script, or compile the new adapter sources. The optional Java example has no data pack. Forge reported a missing resource-pack descriptor for it. The template also produced its usual flat-world generator warning. Neither prevented the server checks.

The [scripted workshop](../workshop/README.md#a-real-script-callback) subsequently loaded that same compiled Java provider against a newer core and credited committed batches through KubeJS. It also checked same-token replay and persistence.

## Compatibility and identity on Forge 1.16.5

Treat the artifact hash as part of the preview version. Pin the same core and policy jar on the client and server. The [linked workshop](../workshop/chain/events.txt) runs the earlier standalone Java policy jar unchanged with a newer core. Its SHA-256 is `adc31eaf425b757d2c3100ac4ec07a09ae9662e4c088de12ae1cf2800a0ff5e9`. This covers that provider's actual calls. It cannot establish compatibility for every third-party binary.

Keep a provider's registered task ID and filter encoding stable. Add an explicit migration before changing units or how an existing configuration is interpreted. Keep old methods callable during a deprecation period and document the replacement and first compatible build. No method is deprecated by this change. A provider that references a new type such as `Metrics.MultiProbe` or `CommittedChain` needs a core containing that type. Build optional integrations separately so the JVM can load core with the integration absent.

* Use one network identity for all nodes of a single active network. For a SUM across independent networks, a `Metrics.MultiProbe` also receives a set of physical keys shared for this one objective evaluation. Use stable equality keys, including the dimension for block positions. Acquire only loaded, authorized data. Stage new keys until the whole reading succeeds. Never retain the set. A normal non-SUM read uses an empty set for just that reading.
* For additive parts, return the total of new parts and return −2 if every part was already counted. If all you have is an aggregate and one endpoint overlaps, return `Metrics.unavailable(Metrics.Failure.STRUCTURE)`. Core discards the entire sum, including earlier contributions. A negative reading cannot satisfy an at-most-zero objective. Avoid recursive network reads and reject opaque cycles when the physical source cannot be verified.
* A registration lasts for the process. Keep world, player, handler and network references out of policies. Release per-world state on server stop. Invalidate source identities on removal, split, merge or chunk unload. Compare deterministic IDs on both sides. Never use filter text as proof of ownership.
* Use `Processing.registerWithoutRecipe` for operation types with no verifiable recipe. Send actual committed quantities through the corresponding methods on `ResourceEvents`. Use `CommittedChain` only when the integration observes both commits and carries the one-use handle with the intermediate batch. See [tested calls and sampling tags](../workshop/README.md).
