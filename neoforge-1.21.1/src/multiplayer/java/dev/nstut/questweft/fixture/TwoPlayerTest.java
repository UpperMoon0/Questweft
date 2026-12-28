package dev.nstut.questweft.fixture;

import net.minecraft.gametest.framework.GameTestServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Vanilla's test-only player list has exactly one slot. */
@Mixin(GameTestServer.class)
abstract class TwoPlayerTest {
    @ModifyConstant(method = "initServer", constant = @Constant(intValue = 1, ordinal = 0), require = 1, allow = 1)
    private int questweft$slots(int original) { return 2; }
}
