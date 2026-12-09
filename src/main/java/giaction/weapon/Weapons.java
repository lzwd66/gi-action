package giaction.weapon;

import com.google.gson.Gson;
import giaction.GIAction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public final class Weapons {
    private static final String CATALOG = "/data/giaction/weapons/catalog.json";
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, GIAction.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GIAction.MOD_ID);
    private static final List<RegistryObject<WeaponItem>> REGISTERED = loadCatalog().stream()
            .map(definition -> ITEMS.register(definition.name(), () -> new WeaponItem(definition)))
            .toList();
    public static final RegistryObject<Item> PREVIEW_SPEAR =
            ITEMS.register("preview_spear", () -> new Item(new Item.Properties()));

    private Weapons() {}

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        TABS.register("weapons", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.giaction.weapons"))
                .icon(() -> REGISTERED.stream().map(RegistryObject::get)
                        .filter(weapon -> !weapon.definition().hidden())
                        .findFirst().orElseThrow().getDefaultInstance())
                .displayItems((parameters, output) -> REGISTERED.stream().map(RegistryObject::get)
                        .filter(weapon -> !weapon.definition().hidden())
                        .forEach(output::accept))
                .build());
        TABS.register(bus);
    }

    public static List<RegistryObject<WeaponItem>> registered() {
        return REGISTERED;
    }

    public static ItemStack starter(WeaponDefinition.Type type) {
        String id = switch (type) {
            case SWORD -> "dull-blade";
            case CLAYMORE -> "waster-greatsword";
            case BOW -> "hunters-bow";
            case CATALYST -> "apprentices-notes";
            case POLEARM -> "beginners-protector";
        };
        return ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, id))
                .getDefaultInstance();
    }

    private static List<WeaponDefinition> loadCatalog() {
        try (InputStream input = Weapons.class.getResourceAsStream(CATALOG)) {
            if (input == null) {
                throw new IllegalStateException("Weapon catalog missing. Run tools/import_weapons.py.");
            }
            var reader = new InputStreamReader(input, StandardCharsets.UTF_8);
            return Arrays.asList(new Gson().fromJson(reader, WeaponDefinition[].class));
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read the weapon catalog", exception);
        }
    }
}
