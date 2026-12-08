package giaction.party;

import giaction.GIAction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

public final class CharacterMaterials {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, GIAction.MOD_ID);
    private static final RegistryObject<Item> A1 = material("a1");
    private static final RegistryObject<Item> A2 = material("a2");
    private static final RegistryObject<Item> A3 = material("a3");
    private static final RegistryObject<Item> A4 = material("a4");
    private static final RegistryObject<Item> B = material("b");
    private static final RegistryObject<Item> C = material("c");
    private static final RegistryObject<Item> D1 = material("d1");
    private static final RegistryObject<Item> D2 = material("d2");
    private static final RegistryObject<Item> D3 = material("d3");
    private static final List<RegistryObject<Item>> A = List.of(A1, A2, A2, A3, A3, A4);
    private static final List<RegistryObject<Item>> D = List.of(D1, D1, D2, D2, D3, D3);
    private static final int[] COUNT_A = {1, 3, 3, 3, 6, 6};
    private static final int[] COUNT_B = {0, 2, 4, 8, 12, 20};
    private static final int[] COUNT_C = {3, 10, 20, 30, 45, 60};
    private static final int[] COUNT_D = {3, 15, 12, 18, 12, 24};

    private CharacterMaterials() {}

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }

    private static RegistryObject<Item> material(String id) {
        return ITEMS.register("ascension_" + id, () -> new Item(new Item.Properties()));
    }

    public static List<Cost> costs(CharacterProgress progress) {
        if (!progress.canAscend()) {
            return List.of();
        }
        int i = progress.ascension();
        var costs = new ArrayList<Cost>(4);
        costs.add(new Cost(A.get(i).get(), COUNT_A[i]));
        if (COUNT_B[i] > 0) {
            costs.add(new Cost(B.get(), COUNT_B[i]));
        }
        costs.add(new Cost(C.get(), COUNT_C[i]));
        costs.add(new Cost(D.get(i).get(), COUNT_D[i]));
        return costs;
    }

    public record Cost(Item item, int amount) {
        public int owned(Inventory inventory) {
            return inventory.items.stream().filter(stack -> stack.is(item)).mapToInt(stack -> stack.getCount()).sum();
        }

        void consume(Inventory inventory) {
            int remaining = amount;
            for (var stack : inventory.items) {
                if (remaining == 0) {
                    break;
                }
                if (stack.is(item)) {
                    int spent = Math.min(remaining, stack.getCount());
                    stack.shrink(spent);
                    remaining -= spent;
                }
            }
        }
    }
}
