package giaction.party;

import giaction.GIAction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public final class CharacterMaterials {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, GIAction.MOD_ID);
    private static final RegistryObject<Item> A1 = material("a1");
    private static final RegistryObject<Item> A2 = material("a2");
    private static final RegistryObject<Item> A3 = material("a3");
    private static final RegistryObject<Item> A4 = material("a4");
    private static final RegistryObject<Item> B = material("b");
    private static final RegistryObject<Item> C = material("c");
    private static final RegistryObject<Item> O = material("o");
    private static final RegistryObject<Item> D1 = material("d1");
    private static final RegistryObject<Item> D2 = material("d2");
    private static final RegistryObject<Item> D3 = material("d3");
    private static final List<RegistryObject<Item>> E = List.of(material("e1"), material("e2"), material("e3"));
    private static final List<RegistryObject<Item>> X = List.of(material("x1"), material("x2"), material("x3"), material("x4"));
    private static final List<RegistryObject<Item>> A = List.of(A1, A2, A2, A3, A3, A4);
    private static final List<RegistryObject<Item>> D = List.of(D1, D1, D2, D2, D3, D3);
    private static final int[] COUNT_A = {1, 3, 3, 3, 6, 6};
    private static final int[] COUNT_B = {0, 2, 4, 8, 12, 20};
    private static final int[] COUNT_C = {3, 10, 20, 30, 45, 60};
    private static final int[] COUNT_D = {3, 15, 12, 18, 12, 24};
    private static final int[][] WEAPON_D = {{3,2,1,1,1},{12,8,5,5,2},{9,6,4,3,2},{14,9,6,5,3},{9,6,4},{14,12,8}};
    private static final int[][] WEAPON_E = {{5,3,2,1,1},{18,12,8,4,4},{9,6,4,3,2},{18,12,8,4,4},{14,9,6},{27,18,12}};
    private static final int[][] WEAPON_X = {{5,3,2,1,1},{5,3,2,1,1},{9,6,4,3,2},{5,3,2,1,1},{9,6,4},{6,4,3}};
    private static final int[] X_TIER = {0, 1, 1, 2, 2, 3};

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
        return characterCosts(progress.ascension());
    }

    private static List<Cost> characterCosts(int i) {
        var costs = new ArrayList<Cost>(4);
        costs.add(new Cost(A.get(i).get(), COUNT_A[i]));
        if (COUNT_B[i] > 0) {
            costs.add(new Cost(B.get(), COUNT_B[i]));
        }
        costs.add(new Cost(C.get(), COUNT_C[i]));
        costs.add(new Cost(D.get(i).get(), COUNT_D[i]));
        return costs;
    }

    public static List<Cost> weaponCosts(int rarity, int ascension) {
        if (rarity < 1 || rarity > 5 || ascension < 0 || ascension >= (rarity < 3 ? 4 : 6)) {
            return List.of();
        }
        int star = 5 - rarity;
        return List.of(new Cost(D.get(ascension).get(), WEAPON_D[ascension][star]),
                new Cost(E.get(ascension / 2).get(), WEAPON_E[ascension][star]),
                new Cost(X.get(X_TIER[ascension]).get(), WEAPON_X[ascension][star]));
    }

    public static List<Cost> talentCosts(LightTalent.Upgrade upgrade) {
        var items = new ArrayList<Cost>(4);
        items.add(new Cost(X.get(upgrade.tier() - 1).get(), upgrade.x()));
        items.add(new Cost(switch (upgrade.tier()) {
            case 1 -> D1.get();
            case 2 -> D2.get();
            default -> D3.get();
        }, upgrade.d()));
        if (upgrade.o() > 0) {
            items.add(new Cost(O.get(), upgrade.o()));
        }
        if (upgrade.netherite()) {
            items.add(new Cost(net.minecraft.world.item.Items.NETHERITE_BLOCK, 1));
        }
        return items;
    }

    public static List<Cost> allCosts(int weaponRarity) {
        var counts = new LinkedHashMap<Item, Integer>();
        for (int stage = 0; stage < 6; stage++) {
            var costs = weaponRarity == 0 ? characterCosts(stage) : weaponCosts(weaponRarity, stage);
            costs.forEach(cost -> counts.merge(cost.item(), cost.amount(), Integer::sum));
        }
        return counts.entrySet().stream().map(entry -> new Cost(entry.getKey(), entry.getValue())).toList();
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
