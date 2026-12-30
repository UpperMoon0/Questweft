# NeoForge 1.21.1 review checks

Run the module's build, then runGameTestServer with -Pacceptance. With the installed
adapter pack and software rendering, set QUESTWEFT_EDITOR_PACK=1 and QUESTWEFT_CAPTURE_EDITOR=1
and run the module's runClient with -PeditorTest. Use JDK 21 for 1.21.1 and JDK 25 for 26.1.2.

[Server checks](server.txt) include changes from 3cbfe00. An empty string, malformed ID,
missing registry entry and minecraft:empty all precede 500 mB of water with the same
operation object. The canonical duplicate is ignored. Final credit is 500 mB. Simultaneous
delivery and job reports satisfy two already open goals. The dependent job waits for a second operation.

[Editor checks](editor.txt) include the blank chapter interaction plus direct FTB draft
checks for both payment types. Blank, air, malformed, shorthand and missing payment IDs
are rejected. The item selection overrides typed air and saves minecraft:bread. The compound
selector rejects blank and repeated members, discards a cancelled change and saves two members.
These are isolated client checks. They do not establish network propagation of these particular edits.

The Mekanism pack also tests the hydrogen selector and both SPS tasks. The latter save
antimatter and polonium respectively without recipe, input or item picker controls.
