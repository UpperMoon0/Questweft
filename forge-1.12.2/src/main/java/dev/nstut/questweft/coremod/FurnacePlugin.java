package dev.nstut.questweft.coremod;

import java.util.Map;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

@IFMLLoadingPlugin.Name("QuestweftLegacyFurnace")
@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.SortingIndex(1001)
@IFMLLoadingPlugin.TransformerExclusions("dev.nstut.questweft.coremod.")
public final class FurnacePlugin implements IFMLLoadingPlugin {
    public String[] getASMTransformerClass() { return new String[]{FurnaceTransformer.class.getName(), HopperTransformer.class.getName(), SharedClaimTransformer.class.getName(), EditorTransformer.class.getName()}; }
    public String getModContainerClass() { return null; }
    public String getSetupClass() { return null; }
    public void injectData(Map<String, Object> data) {}
    public String getAccessTransformerClass() { return null; }
}
