package giaction.artifact;

import com.google.gson.Gson;
import giaction.GIAction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public final class Artifacts {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, GIAction.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GIAction.MOD_ID);
    private static final List<SetDefinition> SETS = loadCatalog();
    private static final List<RegistryObject<ArtifactItem>> PIECES = SETS.stream()
            .flatMap(set -> set.pieces.stream().map(piece ->
                    ITEMS.register("artifact/" + piece.name, () -> new ArtifactItem(set, piece.slot))))
            .toList();

    private Artifacts() {}

    public static void register(IEventBus bus) {
        ArtifactLockNetwork.register();
        ITEMS.register(bus);
        TABS.register("artifacts", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.giaction.artifacts"))
                .icon(() -> PIECES.get(0).get().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    for (int round = 0; round < 5; round++) {
                        int firstPiece = PIECES.size();
                        var sets = SETS.listIterator(SETS.size());
                        while (sets.hasPrevious()) {
                            SetDefinition set = sets.previous();
                            firstPiece -= set.pieces.size();
                            int rarity = set.maxRarity - round;
                            if (rarity < set.minRarity) {
                                continue;
                            }
                            for (int piece = 0; piece < set.pieces.size(); piece++) {
                                output.accept(PIECES.get(firstPiece + piece).get().template(rarity));
                            }
                        }
                    }
                })
                .build());
        TABS.register(bus);
    }

    public static List<RegistryObject<ArtifactItem>> registered() {
        return PIECES;
    }

    private static List<SetDefinition> loadCatalog() {
        try (var input = Artifacts.class.getResourceAsStream("/data/giaction/artifacts/catalog.json")) {
            if (input == null) {
                throw new IllegalStateException("Artifact catalog missing. Run tools/import_artifacts.py.");
            }
            var reader = new InputStreamReader(input, StandardCharsets.UTF_8);
            return Arrays.stream(new Gson().fromJson(reader, SetDefinition[].class))
                    .sorted(Comparator.comparingInt(SetDefinition::id)).toList();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read the artifact catalog", exception);
        }
    }

    record SetDefinition(int id, String name, int minRarity, int maxRarity, List<Integer> bonuses,
                         List<PieceDefinition> pieces) {}

    record PieceDefinition(String name, ArtifactSlot slot) {}
}
