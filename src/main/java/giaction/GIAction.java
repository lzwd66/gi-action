package giaction;

import giaction.artifact.Artifacts;
import giaction.artifact.table.ReturningTable;
import giaction.party.PartyNetwork;
import giaction.weapon.Weapons;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(GIAction.MOD_ID)
public final class GIAction {
    public static final String MOD_ID = "giaction";

    public GIAction(FMLJavaModLoadingContext context) {
        Weapons.register(context.getModEventBus());
        Artifacts.register(context.getModEventBus());
        ReturningTable.register(context.getModEventBus());
        PartyNetwork.register();
    }
}
