package giaction;

import giaction.weapon.Weapons;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(GIAction.MOD_ID)
public final class GIAction {
    public static final String MOD_ID = "giaction";

    public GIAction(FMLJavaModLoadingContext context) {
        Weapons.register(context.getModEventBus());
    }
}
