# Questweft task index

This index lists English task labels from the preview source trees. Optional dependencies can change registration. A shared ID can have different units or filters across Minecraft versions. Follow each adapter guide before porting a quest. A dash indicates an absent label. N/A indicates an unavailable build. For acceptance status see the validation report.

## [Questweft](https://github.com/UpperMoon0/Questweft/blob/feat/initial-implementation/docs/parity.md)

| Task ID | Label on latest listed build | 1.12.2 | 1.16.5 | 1.20.1 | 1.21.1 | 26.1.2 |
|---|---|---|---|---|---|---|
| `questweft:chain_production` | Linked two-stage production | Yes | — | — | Yes | Yes |
| `questweft:compound` | Compound objective | Yes | Yes | Yes | Yes | Yes |
| `questweft:cooking` | Furnaces cooking | — | Yes | — | — | — |
| `questweft:efficiency` | Best conversion efficiency (basis points) | Yes | Yes | Yes | Yes | Yes |
| `questweft:energy` | Stored energy (FE) | Yes | Yes | Yes | Yes | Yes |
| `questweft:energy_consumption` | Energy consumed (FE) | Yes | Yes | Yes | Yes | Yes |
| `questweft:energy_generation` | Energy generated (FE) | Yes | Yes | Yes | Yes | Yes |
| `questweft:external_targets` | Distinct external storage targets | — | — | — | Yes | Yes |
| `questweft:fluid` | Fluid stored (mB) | Yes | Yes | Yes | Yes | Yes |
| `questweft:fluid_production` | Fluid produced (mB) | Yes | Yes | Yes | Yes | Yes |
| `questweft:furnace_active` | Furnace burning fuel | Yes | — | — | — | — |
| `questweft:furnace_lit` | Lit furnaces | — | — | Yes | Yes | Yes |
| `questweft:hand_in` | Hand in items (/questweft deliver) | Yes | Yes | Yes | Yes | Yes |
| `questweft:infrastructure` | Loaded infrastructure | Yes | Yes | Yes | Yes | Yes |
| `questweft:ingredient_consumed` | Recipe ingredients consumed | — | — | Yes | — | — |
| `questweft:item_delivery` | Items surrendered to an order | Yes | Yes | Yes | Yes | Yes |
| `questweft:item_production` | Items manufactured | Yes | Yes | Yes | Yes | Yes |
| `questweft:item_throughput` | Items transferred (gross) | Yes | Yes | Yes | Yes | Yes |
| `questweft:items` | Items in stock | Yes | Yes | Yes | Yes | Yes |
| `questweft:personal_hand_in` | Personal hand-in (/questweft personal <task-id> <amount>) | Yes | Yes | Yes | Yes | Yes |
| `questweft:unavailable` | Missing Questweft integration (read only) | — | — | — | Yes | Yes |

## [Questweft-Create](https://github.com/UpperMoon0/Questweft-Create/blob/feat/initial-implementation/docs/tasks.md)

| Task ID | Label on latest listed build | 1.12.2 | 1.16.5 | 1.20.1 | 1.21.1 | 26.1.2 |
|---|---|---|---|---|---|---|
| `questweft_create:assembly_output` | Final sequenced assembly items produced | — | — | Yes | — | N/A |
| `questweft_create:attached_engines` | Create • Attached steam engines | — | — | Yes | Yes | N/A |
| `questweft_create:bearing` | Create • Turning assembled bearing | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:belt_pressing` | Create • Belt press operations | — | Yes | Yes | Yes | N/A |
| `questweft_create:blasting` | Create • Fan blasting | — | Yes | Yes | Yes | N/A |
| `questweft_create:boiler_level` | Create • Active boiler level | — | — | Yes | Yes | N/A |
| `questweft_create:burner_ticks` | Blaze burner fuel ticks | Yes | — | — | — | N/A |
| `questweft_create:capacity` | Create • Network capacity (SU) | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:compacting` | Create • Basin compactions | — | Yes | Yes | Yes | N/A |
| `questweft_create:consumed_su` | Create • Local stress impact (SU) | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:consumers` | Loaded kinetic network stress consumers | — | — | Yes | — | N/A |
| `questweft_create:cooking` | Create • Fan cooking on depots | Yes | — | — | — | N/A |
| `questweft_create:crank_workers` | Create • Occupied slots on a generating crank | — | — | Yes | Yes | N/A |
| `questweft_create:crushing` | Create • Crushing batches | — | Yes | Yes | Yes | N/A |
| `questweft_create:cutting` | Create • Mechanical saw batches | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:cutting_output` | Mechanical Saw primary items produced | — | — | Yes | — | N/A |
| `questweft_create:deploying` | Create • Deployer belt operations | — | Yes | Yes | Yes | N/A |
| `questweft_create:depot_pressing` | Create • Depot press operations | Yes | — | — | — | N/A |
| `questweft_create:docked_carriages` | Create • Carriages at station | — | — | Yes | Yes | N/A |
| `questweft_create:draining` | Create • Successful item drain operations | — | Yes | Yes | Yes | N/A |
| `questweft_create:filling` | Create • Successful spout fills | — | Yes | Yes | Yes | N/A |
| `questweft_create:fluid_throughput` | Create • Fluid transferred (gross mB) | — | Yes | — | — | N/A |
| `questweft_create:fluid_transfer` | Fluid transferred at network inlet (gross mB) | — | — | — | Yes | N/A |
| `questweft_create:flywheel` | Create • Generating flywheel | Yes | Yes | — | — | N/A |
| `questweft_create:generated_su` | Create • Generator capacity (SU) | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:generator_rpm` | Create • Generator speed (RPM) | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:haunting` | Create • Fan haunting | — | — | Yes | Yes | N/A |
| `questweft_create:loaded_members` | Create • Loaded kinetic members | — | Yes | — | — | N/A |
| `questweft_create:loaded_sources` | Create • Loaded kinetic sources | — | Yes | — | — | N/A |
| `questweft_create:mechanical_crafting` | Create • Mechanical crafter operations | — | Yes | Yes | Yes | N/A |
| `questweft_create:members` | Create • Network members | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:milling` | Create • Millstone operations | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:milling_extra` | Millstone second distinct stored product (items) | — | — | Yes | — | N/A |
| `questweft_create:milling_output` | Millstone first stored product (items) | — | — | Yes | — | N/A |
| `questweft_create:mixing` | Create • Mixer operations | — | Yes | Yes | Yes | N/A |
| `questweft_create:moving_blocks` | Create • Blocks on a turning bearing | — | Yes | Yes | Yes | N/A |
| `questweft_create:negative_rpm` | Create • Negative rotation (RPM) | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:overstressed` | Create • Overstressed network | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:package_pickup` | Create • Automated package pickups | — | — | Yes | Yes | N/A |
| `questweft_create:positive_rpm` | Create • Positive rotation (RPM) | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:press_motion` | Mechanical press stroke | Yes | — | — | — | N/A |
| `questweft_create:pressurized_faces` | Create • Pressurized fluid connections | — | — | Yes | Yes | N/A |
| `questweft_create:pumped_fluid` | Water or fluid pumped directly between tanks (mB) | — | — | Yes | — | N/A |
| `questweft_create:queued_batches` | Create • Outgoing package batches in queue | — | — | Yes | Yes | N/A |
| `questweft_create:rail_delivery` | Create • Rail order (consumes addressed parcels) | — | — | Yes | Yes | N/A |
| `questweft_create:rail_items` | Create • Rail freight items held at destination | — | — | Yes | Yes | N/A |
| `questweft_create:rail_packages` | Create • Rail packages held at destination | — | — | Yes | Yes | N/A |
| `questweft_create:rpm` | Create • Rotation speed (RPM) | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:satisfied_panels` | Create • Satisfied factory panels | — | — | Yes | Yes | N/A |
| `questweft_create:sequenced_assembly` | Create • Finished sequenced assemblies | — | Yes | Yes | Yes | N/A |
| `questweft_create:smoking` | Create • Fan smoking | — | Yes | Yes | Yes | N/A |
| `questweft_create:sources` | Loaded kinetic network sources | — | — | Yes | — | N/A |
| `questweft_create:spare_capacity` | Create • Spare capacity (SU) | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:steam_rpm` | Create • Steam shaft speed (RPM) | — | — | Yes | Yes | N/A |
| `questweft_create:stock_link` | Create • Enabled stock link with packager | — | — | Yes | Yes | N/A |
| `questweft_create:stress` | Create • Network load (SU) | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:tier_rpm` | Create • Tier-specific rotation speed (RPM) | — | — | Yes | Yes | N/A |
| `questweft_create:turning` | Create • Meet operating speed | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:unpacking` | Create • Accepted nonempty unpacking operations | — | — | Yes | Yes | N/A |
| `questweft_create:utilization` | Create • Network utilization (%) | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:washing` | Create • Fan washing | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:water_wheel` | Create • Working water wheel | Yes | Yes | Yes | Yes | N/A |
| `questweft_create:windmill` | Create • Working windmill | — | Yes | Yes | Yes | N/A |
| `questweft_create:world_pressing` | Create • In-world press operations | Yes | Yes | Yes | Yes | N/A |

## [Questweft-Mekanism](https://github.com/UpperMoon0/Questweft-Mekanism/blob/feat/initial-implementation/docs/COMPATIBILITY.md)

| Task ID | Label on latest listed build | 1.12.2 | 1.16.5 | 1.20.1 | 1.21.1 | 26.1.2 |
|---|---|---|---|---|---|---|
| `questweft_mekanism:boiler_formed` | Formed thermoelectric boiler | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:boiler_heaters` | Boiler superheating elements | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:boiler_rate` | Thermoelectric Boiler boiling (mB/t) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:boiler_steam` | Boiler steam stored (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:boiler_water` | Boiler water stored (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:cable_capacity` | Cable network capacity (J) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:cable_energy` | Cable network buffer (J) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:cable_nodes` | Universal Cable count | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:chemical_consumption` | Crystallizer chemical consumed (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:chemical_production` | Oxidizer chemical produced (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:chemical_stock` | Stored chemical (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:energy_input` | Mekanism machine energy received (J/t) | — | — | Yes | — | N/A |
| `questweft_mekanism:energy_joules` | Stored Mekanism energy (J) | Yes | — | — | — | N/A |
| `questweft_mekanism:energy_stored` | Stored Mekanism energy (J) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:evaporation_formed` | Thermal Evaporation Plant formed | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:evaporation_height` | Thermal Evaporation Plant height | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:evaporation_output` | Evaporation output stock (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:factory_active_lanes` | Active factory lanes | Yes | — | — | — | N/A |
| `questweft_mekanism:factory_lanes` | Active factory lanes | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:factory_output` | Factory primary items produced | — | — | Yes | — | N/A |
| `questweft_mekanism:factory_partial` | Factory lanes with partial work | Yes | — | — | — | N/A |
| `questweft_mekanism:factory_processing` | Completed Mekanism factory operations | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:factory_usage` | Factory energy consumption (J/t) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fission_boil` | Fission reactor boiling (mB/t) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fission_burn_rate` | Fissile fuel burned (µB/t) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fission_burning` | Fission reactor burning | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fission_coolant` | Fission gas coolant (mB) | — | Yes | — | — | N/A |
| `questweft_mekanism:fission_damage` | Fission reactor damage (percent) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fission_formed` | Formed fission reactor | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fission_fuel` | Fissile fuel stock (mB) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fission_gas_coolant` | Fission gas coolant (mB) | — | — | Yes | — | N/A |
| `questweft_mekanism:fission_heated` | Fission heated coolant (mB) | — | Yes | Yes | — | N/A |
| `questweft_mekanism:fission_temperature` | Fission casing temperature (K) | — | — | Yes | — | N/A |
| `questweft_mekanism:fission_waste` | Reactor nuclear waste stock (mB) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fission_water` | Fission cooling water (mB) | — | Yes | Yes | — | N/A |
| `questweft_mekanism:fusion_burning` | Fusion reactor burning | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fusion_case` | Fusion casing temperature (K) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fusion_deuterium` | Fusion deuterium stock (mB) | — | Yes | Yes | — | N/A |
| `questweft_mekanism:fusion_formed` | Formed fusion reactor | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fusion_fuel` | Fusion D-T fuel stock (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fusion_injection` | Fusion configured injection (mB/t) | — | — | Yes | — | N/A |
| `questweft_mekanism:fusion_plasma` | Fusion plasma temperature (K) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:fusion_steam` | Fusion steam stock (mB) | — | Yes | Yes | — | N/A |
| `questweft_mekanism:fusion_tritium` | Fusion tritium stock (mB) | — | Yes | Yes | — | N/A |
| `questweft_mekanism:fusion_water` | Fusion cooling water (mB) | — | Yes | Yes | — | N/A |
| `questweft_mekanism:gas_stored` | Stored gas (mB) | Yes | — | — | — | N/A |
| `questweft_mekanism:infusion_consumed` | Infusion material consumed (mB) | — | — | — | Yes | N/A |
| `questweft_mekanism:infusion_consumption` | Infusion material consumed (units) | Yes | — | — | — | N/A |
| `questweft_mekanism:machine_active` | Mekanism machine active | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:machine_output` | Machine primary items produced | — | — | Yes | — | N/A |
| `questweft_mekanism:machine_processing` | Completed Mekanism machine operations | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:matrix_capacity` | Induction Matrix capacity (J) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:matrix_capacity_fe` | Induction Matrix capacity (FE) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:matrix_cells` | Induction Matrix cells | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:matrix_energy` | Induction Matrix stored energy (J) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:matrix_formed` | Induction Matrix formed | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:matrix_input` | Induction Matrix charging (J/t) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:matrix_output` | Induction Matrix discharge (J/t) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:matrix_providers` | Induction Matrix providers | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:matrix_storage` | Induction Matrix capacity (J) | Yes | — | — | — | N/A |
| `questweft_mekanism:matrix_transfer` | Induction Matrix transfer limit (J/t) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:miner_active` | Digital Miner active | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:miner_output` | Drops collected by Digital Miner | Yes | — | Yes | Yes | N/A |
| `questweft_mekanism:pigment_extracted` | Pigment extracted (mB) | — | — | Yes | Yes | N/A |
| `questweft_mekanism:pigment_used` | Painting pigment consumed (mB) | — | — | — | Yes | N/A |
| `questweft_mekanism:pipe_capacity` | Pipe network capacity (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:pipe_fluid` | Pipe network buffer (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:pipe_nodes` | Mechanical Pipe count | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:pipe_transfer` | Pipe network output (mB/t) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:qio_capacity` | QIO item capacity | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:qio_drives` | QIO drives installed | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:qio_export` | Items dispatched from QIO | — | — | Yes | Yes | N/A |
| `questweft_mekanism:qio_import` | Items imported into QIO | — | — | Yes | Yes | N/A |
| `questweft_mekanism:qio_stock` | QIO items stored | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:qio_type_capacity` | QIO item type capacity | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:qio_types` | QIO distinct stored item types | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:slurry_cleaned` | Washed slurry produced (mB) | — | — | Yes | — | N/A |
| `questweft_mekanism:slurry_consumed` | Washer chemical consumed (mB) | — | — | — | Yes | N/A |
| `questweft_mekanism:slurry_used` | Slurry used for washing (mB) | — | — | Yes | — | N/A |
| `questweft_mekanism:slurry_washed` | Washer chemical produced (mB) | — | — | — | Yes | N/A |
| `questweft_mekanism:sps_antimatter` | SPS antimatter stored (mB) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:sps_antimatter_produced` | SPS antimatter produced (total mB) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:sps_consumption` | SPS polonium consumed (mB per 20 ticks) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:sps_energy` | SPS energy received (J/t) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:sps_formed` | Formed supercritical phase shifter | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:sps_master` | SPS reaction source (bind here) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:sps_polonium_consumed` | SPS polonium consumed (total mB) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:sps_production` | SPS antimatter produced (mB per 20 ticks) | — | Yes | Yes | Yes | N/A |
| `questweft_mekanism:transporter_delivery` | Items delivered by transporter | — | — | Yes | Yes | N/A |
| `questweft_mekanism:transporter_insertions` | Logistical transporter items inserted (last 20 ticks) | Yes | — | — | — | N/A |
| `questweft_mekanism:transporter_nodes` | Logistical transporter count | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:tube_capacity` | Tube network capacity (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:tube_chemical` | Tube network buffer (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:tube_nodes` | Pressurized Tube count | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:tube_transfer` | Tube network output (mB/t) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:turbine_blades` | Turbine rotor blades | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:turbine_coils` | Turbine electromagnetic coils | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:turbine_condensate` | Turbine water stock (mB) | — | — | Yes | — | N/A |
| `questweft_mekanism:turbine_condensers` | Turbine saturating condensers | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:turbine_flow` | Industrial Turbine steam flow (mB/t) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:turbine_formed` | Formed industrial turbine | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:turbine_input` | Turbine steam accepted (mB/t) | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:turbine_power` | Turbine generation (J/t) | — | — | Yes | — | N/A |
| `questweft_mekanism:turbine_production` | Turbine production (J/t) | — | Yes | — | — | N/A |
| `questweft_mekanism:turbine_steam` | Turbine steam stock (mB) | — | Yes | Yes | — | N/A |
| `questweft_mekanism:turbine_vents` | Turbine vents | Yes | Yes | Yes | Yes | N/A |
| `questweft_mekanism:upgrades` | Installed Mekanism upgrades | Yes | Yes | Yes | Yes | N/A |

## [Questweft-AE2](https://github.com/UpperMoon0/Questweft-AE2/blob/feat/initial-implementation/docs/tasks.md)

| Task ID | Label on latest listed build | 1.12.2 | 1.16.5 | 1.20.1 | 1.21.1 | 26.1.2 |
|---|---|---|---|---|---|---|
| `questweft_ae2:accepted_output` | AE2 · Items accepted by crafting requesters | — | Yes | — | — | N/A |
| `questweft_ae2:adhoc_free` | AE2 · Free channels on ad hoc grid | — | — | Yes | — | N/A |
| `questweft_ae2:assembled_items` | AE2 · Items made by assemblers | — | — | Yes | — | N/A |
| `questweft_ae2:assembly` | AE2 · Molecular assembler crafts | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:cell_capacity` | AE2 · Basic cell capacity (bytes) | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:cell_percent` | AE2 · Basic cell utilization (%) | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:cell_used` | AE2 · Used basic cell bytes | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:cells` | AE2 · Installed ME cells | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:channel_peak` | AE2 · Peak node channel use (%) | — | Yes | — | — | N/A |
| `questweft_ae2:channels` | AE2 · Channels used | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:completed_fluid` | AE2 · Finished CPU fluid orders (mB) | — | — | Yes | — | N/A |
| `questweft_ae2:completed_fluid_job` | AE2 · Finished fluid CPU jobs | — | — | — | Yes | N/A |
| `questweft_ae2:completed_job` | AE2 - Finished item CPU jobs | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:consumption` | AE2 · Smoothed drain (milli-AE/t) | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:controller` | AE2 · Formed ME controller | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:coprocessors` | AE2 · Total crafting co-processors | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:cpu_bytes` | AE2 · Largest crafting CPU (bytes) | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:cpu_count` | AE2 · Active crafting CPUs | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:delivered_fluid` | AE2 · Fluid accepted by crafting requesters | — | — | Yes | Yes | N/A |
| `questweft_ae2:delivered_item` | AE2 · Items accepted by crafting requesters | — | — | — | Yes | N/A |
| `questweft_ae2:delivered_items` | AE2 · Items accepted by requester | — | — | Yes | — | N/A |
| `questweft_ae2:devices` | AE2 · Active ME nodes | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:exported_fluid` | AE2 · Fluid exported over last 20 ticks | Yes | — | Yes | Yes | N/A |
| `questweft_ae2:exported_fluids` | AE2 · Fluid exported (last 20 ticks) | — | Yes | — | — | N/A |
| `questweft_ae2:exported_items` | AE2 · Items exported over last 20 ticks | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:exporters` | AE2 · Active export buses | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:external_targets` | AE2 · Distinct storage bus targets | Yes | Yes | Yes | — | N/A |
| `questweft_ae2:fluid_jobs` | AE2 · Completed CPU fluid jobs | — | — | Yes | — | N/A |
| `questweft_ae2:fluid_stock` | AE2 · Stored fluid (mB) | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:imported_fluid` | AE2 · Fluid imported over last 20 ticks | Yes | — | Yes | Yes | N/A |
| `questweft_ae2:imported_fluids` | AE2 · Fluid imported (last 20 ticks) | — | Yes | — | — | N/A |
| `questweft_ae2:imported_items` | AE2 · Items imported over last 20 ticks | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:importers` | AE2 · Active import buses | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:item_stock` | AE2 · Stored items | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:jobs` | AE2 · Busy crafting CPUs | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:least_free_channels` | AE2 · Fewest free channels on a cable | Yes | — | — | — | N/A |
| `questweft_ae2:local_channels` | AE2 · Free channels on bound node | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:online` | AE2 · ME network online | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:p2p` | AE2 · Linked P2P outputs | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:p2p_channels` | AE2 · Channels carried by linked ME tunnel outputs | — | Yes | Yes | Yes | N/A |
| `questweft_ae2:patterns` | AE2 · Patterns for item | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:peak_channel_percent` | AE2 · Highest active cable utilization | — | — | Yes | Yes | N/A |
| `questweft_ae2:peak_channel_use` | AE2 · Peak cable utilization (%) | Yes | — | — | — | N/A |
| `questweft_ae2:power` | AE2 · Stored power (AE) | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:power_capacity` | AE2 · Power capacity (AE) | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:requested_assembly` | AE2 · Pushed molecular assembler crafts | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:wireless` | AE2 · Active wireless access points | Yes | Yes | Yes | Yes | N/A |
| `questweft_ae2:wireless_clients` | AE2 · Open wireless terminals | Yes | — | Yes | — | N/A |
| `questweft_ae2:wireless_users` | AE2 · Connected wireless terminal users | — | Yes | — | Yes | N/A |

## [Questweft-Refined-Storage](https://github.com/UpperMoon0/Questweft-Refined-Storage/blob/feat/initial-implementation/docs/tasks.md)

| Task ID | Label on latest listed build | 1.12.2 | 1.16.5 | 1.20.1 | 1.21.1 | 26.1.2 |
|---|---|---|---|---|---|---|
| `questweft_refined_storage:completed_external_job` | Refined Storage · External item orders fulfilled | — | — | — | Yes | Yes |
| `questweft_refined_storage:completed_fluid_job` | Refined Storage · External fluid orders fulfilled | — | — | — | Yes | Yes |
| `questweft_refined_storage:completed_job` | Refined Storage · Completed internal orders | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:consumed_energy` | Refined Storage · Controller FE spent (20 ticks) | Yes | — | Yes | — | — |
| `questweft_refined_storage:consumption` | Refined Storage · Network energy drawn (last 20 ticks) | — | Yes | — | Yes | Yes |
| `questweft_refined_storage:controller` | Refined Storage · Active controllers | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:crafters` | Refined Storage · Active pattern providers | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:demand` | Refined Storage · Active idle demand (FE/t) | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:devices` | Refined Storage · Active network nodes | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:disk_capacity` | Refined Storage · Disk capacity by type | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:disk_percent` | Refined Storage · Disk utilization by type (%) | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:disk_used` | Refined Storage · Used disk space by type | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:disks` | Refined Storage · Installed disks by type | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:exported_fluid` | Refined Storage · Fluid exported (last 20 ticks) | Yes | — | Yes | Yes | Yes |
| `questweft_refined_storage:exported_fluids` | Refined Storage · Fluid exported (last 20 ticks) | — | Yes | — | — | — |
| `questweft_refined_storage:exported_items` | Refined Storage · Items exported (last 20 ticks) | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:exporters` | Refined Storage · Active exporters | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:external` | Refined Storage · Active external storage nodes | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:external_targets` | Refined Storage · Distinct external target positions | Yes | Yes | Yes | — | — |
| `questweft_refined_storage:fluid_job` | Refined Storage · Completed fluid orders | — | Yes | — | — | — |
| `questweft_refined_storage:fluid_jobs` | Refined Storage · Completed fluid jobs | — | — | Yes | — | — |
| `questweft_refined_storage:fluid_order` | Refined Storage · Completed fluid orders (mB) | — | — | Yes | — | — |
| `questweft_refined_storage:fluid_stock` | Refined Storage · Stored fluid (mB) | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:imported_fluid` | Refined Storage · Fluid imported (last 20 ticks) | Yes | — | Yes | Yes | Yes |
| `questweft_refined_storage:imported_fluids` | Refined Storage · Fluid imported (last 20 ticks) | — | Yes | — | — | — |
| `questweft_refined_storage:imported_items` | Refined Storage · Items imported (last 20 ticks) | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:importers` | Refined Storage · Active importers | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:internal_craft` | Refined Storage · Internal autocrafts | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:internal_units` | Refined Storage · Items made internally | — | — | Yes | — | — |
| `questweft_refined_storage:item_stock` | Refined Storage · Stored items | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:jobs` | Refined Storage · Listed crafting tasks | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:network_disk_capacity` | Refined Storage · Network disk capacity by type | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:network_disk_percent` | Refined Storage · Network disk utilization by type (%) | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:network_disk_used` | Refined Storage · Network disk usage by type | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:network_disks` | Refined Storage · Network disks by type | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:online` | Refined Storage · Storage network online | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:patterns` | Refined Storage · Patterns for item | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:power` | Refined Storage · Stored energy (FE) | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:power_capacity` | Refined Storage · Energy capacity (FE) | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:processing_job` | Refined Storage · Completed external item orders | — | Yes | — | — | — |
| `questweft_refined_storage:processing_order` | Refined Storage · Completed processing orders | — | — | Yes | — | — |
| `questweft_refined_storage:processing_patterns` | Refined Storage · Processing patterns | — | — | — | Yes | Yes |
| `questweft_refined_storage:wireless` | Refined Storage · Active wireless transmitters | Yes | Yes | Yes | Yes | Yes |
| `questweft_refined_storage:wireless_clients` | Refined Storage · Open wireless sessions | Yes | — | Yes | — | — |
| `questweft_refined_storage:wireless_users` | Refined Storage · Connected wireless grid users | — | Yes | — | Yes | Yes |

## Catalog totals

- forge-1.12.2 — 166 task labels
- forge-1.16.5 — 201 task labels
- forge-1.20.1 — 241 task labels
- neoforge-1.21.1 — 218 task labels
- neoforge-26.1.2 — 52 task labels
