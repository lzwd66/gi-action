package giaction;

import giaction.artifact.Artifacts;
import giaction.artifact.table.ReturningTable;
import giaction.client.ClientSettings;
import giaction.interaction.InteractionNetwork;
import giaction.movement.MotionNetwork;
import giaction.party.CharacterMaterials;
import giaction.party.PartyNetwork;
import giaction.party.StellaItem;
import giaction.weapon.EnhancementOre;
import giaction.weapon.Weapons;
import giaction.world.WorldLevelNetwork;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import software.bernie.geckolib.GeckoLib;

@Mod(GIAction.MOD_ID)
public final class GIAction {
    public static final String MOD_ID = "giaction";

    public GIAction(FMLJavaModLoadingContext context) {
        GeckoLib.initialize();
        giaction.element.DendroCore.TYPES.register(context.getModEventBus());
        Weapons.register(context.getModEventBus());
        Artifacts.register(context.getModEventBus());
        ReturningTable.register(context.getModEventBus());
        CharacterMaterials.register(context.getModEventBus());
        EnhancementOre.register(context.getModEventBus());
        StellaItem.register(context.getModEventBus());
        PartyNetwork.register();
        WorldLevelNetwork.register();
        MotionNetwork.register();
        giaction.world.DamageNumbers.register();
        giaction.element.ElementNetwork.register();
        InteractionNetwork.register();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSettings.register(context));
    }
}
