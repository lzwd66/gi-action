package giaction.party;

import giaction.artifact.ArtifactStat;
import giaction.weapon.WeaponProgress;
import giaction.world.DamageAttribute;
import net.minecraft.nbt.CompoundTag;

public final class CharacterStats {
    private final CompoundTag effects;
    private final CharacterProgress.Attributes progress;
    private final int weaponAttack;
    private final ArtifactStat weaponStat;
    private final double weaponBonus;
    private final CharacterArtifacts.Bonuses artifacts;
    private final CharacterArtifacts.Bonuses sets;

    CharacterStats(CharacterProgress.Attributes progress, WeaponProgress weapon, CharacterArtifacts.Bonuses artifacts,
                   CharacterArtifacts.Bonuses sets, CompoundTag effects) {
        this.sets = sets;
        this.effects = effects;
        this.progress = progress;
        weaponAttack = weapon.attack();
        var secondary = weapon.definition().secondary();
        weaponStat = secondary == null ? null : weaponStat(secondary.stat());
        weaponBonus = weaponStat == null ? 0 : secondary.valueAt(weapon.level());
        this.artifacts = artifacts;
    }

    public int weaponAttack() {
        return weaponAttack;
    }

    public double base(ArtifactStat stat) {
        return switch (stat) {
            case HP -> progress.hp();
            case ATK -> progress.attack() + weaponAttack;
            case DEF -> progress.defense();
            case CRIT_RATE -> 5;
            case CRIT_DMG -> 50;
            case ENERGY_RECHARGE -> 100;
            default -> 0;
        };
    }

    public double artifactBonus(ArtifactStat stat) {
        return bonus(stat, false);
    }

    public double bonus(ArtifactStat stat) {
        return bonus(stat, true);
    }

    public double total(ArtifactStat stat) {
        return base(stat) + bonus(stat);
    }

    private double bonus(ArtifactStat stat, boolean includeAll) {
        ArtifactStat percentage = switch (stat) {
            case HP -> ArtifactStat.HP_PERCENT;
            case ATK -> ArtifactStat.ATK_PERCENT;
            case DEF -> ArtifactStat.DEF_PERCENT;
            default -> null;
        };
        double flat = value(stat, includeAll);
        return percentage == null ? flat : flat + base(stat) * (value(percentage, includeAll) / 100.0);
    }

    private double value(ArtifactStat stat, boolean includeAll) {
        if (!includeAll) return artifacts.value(stat);
        return artifacts.value(stat) + sets.value(stat) + effects.getDouble(stat.name())
                + (weaponStat == stat ? weaponBonus : 0)
                + (stat == ArtifactStat.ATK_PERCENT ? progress.attackPercent() : 0);
    }

    public double resistance(DamageAttribute type) {
        return effects.getDouble("res." + type.name());
    }

    public double damageBonus(DamageAttribute type) {
        return type == DamageAttribute.LIGHT
                ? DamageAttribute.bestBonus(this) + effects.getDouble("light")
                : total(ArtifactStat.valueOf(type.name())) / 100;
    }

    public double criticalBonus(DamageAttribute type) {
        return effects.getDouble("crit." + type.name());
    }

    public double elevation(DamageAttribute type) {
        return effects.getDouble("elevation." + type.name());
    }

    private static ArtifactStat weaponStat(String name) {
        return switch (name) {
            case "hp" -> ArtifactStat.HP_PERCENT;
            case "atk" -> ArtifactStat.ATK_PERCENT;
            case "def" -> ArtifactStat.DEF_PERCENT;
            case "crit_rate" -> ArtifactStat.CRIT_RATE;
            case "crit_dmg" -> ArtifactStat.CRIT_DMG;
            case "energy_recharge" -> ArtifactStat.ENERGY_RECHARGE;
            case "elemental_mastery" -> ArtifactStat.ELEMENTAL_MASTERY;
            case "physical_dmg" -> ArtifactStat.PHYSICAL;
            default -> null;
        };
    }
}
