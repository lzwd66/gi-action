package giaction.character.traveler_light;

import giaction.character.CharacterKit.TalentCost;
import giaction.character.Talent;
import giaction.party.CharacterMaterials;
import giaction.party.CharacterMaterials.Cost;

import java.util.ArrayList;
import java.util.List;

final class TravelerLightMaterials {
    private TravelerLightMaterials() {}

    private static final List<Upgrade> UPGRADES = List.of(
            new Upgrade(1, 1, 3, 6, 0, false, 12500),
            new Upgrade(2, 2, 2, 3, 0, false, 17500),
            new Upgrade(3, 2, 4, 4, 0, false, 25000),
            new Upgrade(4, 2, 6, 6, 0, false, 30000),
            new Upgrade(4, 2, 9, 9, 0, false, 37500),
            new Upgrade(5, 3, 4, 4, 1, false, 120000),
            new Upgrade(5, 3, 6, 6, 1, false, 260000),
            new Upgrade(6, 3, 12, 9, 2, false, 450000),
            new Upgrade(6, 3, 16, 12, 2, true, 700000));

    static TalentCost upgradeFrom(int level) {
        if (level < 1 || level >= Talent.MAX) return null;
        return Prices.ALL.get(level - 1);
    }

    // Resolve registry objects only once a screen or server requests upgrade costs.
    private static final class Prices {
        static final List<TalentCost> ALL = UPGRADES.stream()
                .map(row -> new TalentCost(row.ascension(), row.funds(), List.copyOf(costs(row))))
                .toList();
    }

    private record Upgrade(int ascension, int tier, int x, int d, int o, boolean netherite, int funds) {}

    private static List<Cost> costs(Upgrade upgrade) {
        var items = new ArrayList<Cost>(4);
        items.add(new Cost(CharacterMaterials.X.get(upgrade.tier() - 1).get(), upgrade.x()));
        items.add(new Cost(switch (upgrade.tier()) {
            case 1 -> CharacterMaterials.D1.get();
            case 2 -> CharacterMaterials.D2.get();
            default -> CharacterMaterials.D3.get();
        }, upgrade.d()));
        if (upgrade.o() > 0) {
            items.add(new Cost(CharacterMaterials.O.get(), upgrade.o()));
        }
        if (upgrade.netherite()) {
            items.add(new Cost(net.minecraft.world.item.Items.NETHERITE_BLOCK, 1));
        }
        return items;
    }
}
