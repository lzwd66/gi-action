package giaction.party;

import giaction.GIAction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class StellaItem extends Item {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, GIAction.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GIAction.MOD_ID);
    public static final RegistryObject<StellaItem> MASTERLESS =
            ITEMS.register("stella_masterless", () -> new StellaItem(null));
    private static final EnumMap<PartyCharacter, RegistryObject<StellaItem>> OWNED = new EnumMap<>(PartyCharacter.class);
    private final PartyCharacter owner;

    private StellaItem(PartyCharacter owner) {
        super(new Properties().rarity(owner != null && owner.kit().rarity() == 4 ? Rarity.EPIC : Rarity.UNCOMMON));
        this.owner = owner;
    }

    public PartyCharacter owner() { return owner; }

    public static void register(IEventBus bus) {
        for (var character : PartyCharacter.values()) {
            OWNED.put(character, ITEMS.register("stella_" + character.id(), () -> new StellaItem(character)));
        }
        ITEMS.register(bus);
        TABS.register("stella", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.giaction.stella"))
                .icon(() -> MASTERLESS.get().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    output.accept(MASTERLESS.get());
                    OWNED.values().forEach(item -> output.accept(item.get()));
                }).build());
        TABS.register(bus);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (entity instanceof ServerPlayer player) redeem(player, stack);
    }

    @SubscribeEvent
    public static void carried(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) {
            ItemStack carried = player.containerMenu.getCarried();
            if (carried.getItem() instanceof StellaItem item) item.redeem(player, carried);
        }
    }

    private void redeem(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return;
        int count = stack.getCount();
        stack.setCount(0);
        ServerParty.collectStella(player, owner, count);
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
    }
}
