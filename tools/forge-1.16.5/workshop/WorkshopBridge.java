package dev.nstut.questweft;

import dev.latvian.kubejs.KubeJSPlugin;
import dev.latvian.kubejs.script.BindingsEvent;

/** Test-only server script entry point. Exposes only the example compactor callback. */
public final class WorkshopBridge extends KubeJSPlugin {
    @Override public void addBindings(BindingsEvent event) {
        if (event.getType().isServer()) event.add("WorkshopExample", new Hooks());
    }

    public static final class Hooks {
        public void afterCommit(Workshop.AfterCommit callback) {
            Workshop.afterCommit(callback);
        }
    }
}
