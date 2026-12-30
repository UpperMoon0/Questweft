package dev.nstut.questweft;

public final class KubePlugin {
    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public static void bindings(dev.latvian.kubejs.script.BindingsEvent event) {
        event.add("QuestweftEvents", new KubeEvents());
    }
}
