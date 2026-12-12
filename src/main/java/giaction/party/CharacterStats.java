package giaction.party;

import giaction.artifact.ArtifactStat;
import giaction.weapon.WeaponProgress;

public final class CharacterStats {
    private final CharacterProgress.Attributes progress;
    private final int weaponAttack;
    private final ArtifactStat weaponStat;
    private final double weaponBonus;
    private final CharacterArtifacts.Bonuses artifacts;

    CharacterStats(CharacterProgress.Attributes progress, WeaponProgress weapon, CharacterArtifacts.Bonuses artifacts) {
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

    private double bonus(ArtifactStat stat, boolean includeWeapon) {
        ArtifactStat percentage = switch (stat) {
            case HP -> ArtifactStat.HP_PERCENT;
            case ATK -> ArtifactStat.ATK_PERCENT;
            case DEF -> ArtifactStat.DEF_PERCENT;
            default -> null;
        };
        double flat = value(stat, includeWeapon);
        return percentage == null ? flat : flat + base(stat) * (value(percentage, includeWeapon) / 100.0);
    }

    private double value(ArtifactStat stat, boolean includeWeapon) {
        return artifacts.value(stat) + (includeWeapon && weaponStat == stat ? weaponBonus : 0)
                + (includeWeapon && stat == ArtifactStat.ATK_PERCENT ? progress.attackPercent() : 0);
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
