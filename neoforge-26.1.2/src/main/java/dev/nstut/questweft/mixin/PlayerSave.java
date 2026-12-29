package dev.nstut.questweft.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Checkpoint just the payer before publishing a milestone to FTB. */
@Mixin(value = PlayerList.class, remap = false)
public interface PlayerSave {
    @Invoker(value = "save", remap = false)
    void questweft$save(ServerPlayer player);
}
