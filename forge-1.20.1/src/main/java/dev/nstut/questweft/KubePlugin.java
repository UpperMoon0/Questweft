package dev.nstut.questweft;

public final class KubePlugin extends dev.latvian.mods.kubejs.KubeJSPlugin {
    @Override public void registerBindings(dev.latvian.mods.kubejs.script.BindingsEvent event) {
        if (event.getType().isServer()) event.add("QuestweftEvents", new KubeEvents());
    }
}
