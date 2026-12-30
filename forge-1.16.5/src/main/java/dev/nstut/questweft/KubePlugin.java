package dev.nstut.questweft;

public final class KubePlugin extends dev.latvian.kubejs.KubeJSPlugin {
    @Override public void addBindings(dev.latvian.kubejs.script.BindingsEvent event) {
        if (event.getType().isServer()) event.add("QuestweftEvents", new KubeEvents());
    }
}
