package dev.nstut.questweft;

public final class KubePlugin implements dev.latvian.mods.kubejs.plugin.KubeJSPlugin {
    @Override public void registerBindings(dev.latvian.mods.kubejs.script.BindingRegistry event) {
        if (event.type().isServer()) event.add("QuestweftEvents", new KubeEvents());
    }
}
