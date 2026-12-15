package giaction.world;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;

import java.util.ArrayList;
import java.util.List;

public final class TargetRules {
    public static final int MAX = 256;
    public static final List<String> NO_LOCK = List.of("*{GINeutral:1b,GIHostile:0b}");
    public static final List<String> IMMUNE = List.of("minecraft:ender_dragon", "minecraft:wither");
    public enum Group {
        LOCK("Untargetable", NO_LOCK), ATTACK("Unattackable", PROTECTED), FREEZE("Unfreezable", IMMUNE);
        public final String key;
        public final List<String> defaults;
        Group(String key, List<String> defaults) { this.key = key; this.defaults = defaults; }
    }
    public static final List<String> PROTECTED = List.of("minecraft:player", "minecraft:villager", "minecraft:wandering_trader",
            "minecraft:horse{Tame:1b}", "minecraft:donkey{Tame:1b}", "minecraft:mule{Tame:1b}",
            "minecraft:llama{Tame:1b}", "minecraft:trader_llama{Tame:1b}",
            "minecraft:skeleton_horse{Tame:1b}", "minecraft:zombie_horse{Tame:1b}",
            "minecraft:camel{Tame:1b}", "minecraft:wolf{Tame:1b}", "minecraft:cat{Tame:1b}",
            "minecraft:parrot{Tame:1b}");

    private record Rule(ResourceLocation type, CompoundTag nbt) {}
    private final List<Rule> rules;
    private final List<String> lines;

    private TargetRules(List<Rule> rules, List<String> lines) {
        this.rules = rules;
        this.lines = List.copyOf(lines);
    }

    public List<String> lines() { return lines; }

    public static TargetRules parse(List<String> lines) {
        if (lines.size() > MAX) return null;
        List<Rule> rules = new ArrayList<>();
        for (String line : lines) {
            if (line.isBlank() || line.length() > 512) return null;
            int brace = line.indexOf('{');
            String name = (brace < 0 ? line : line.substring(0, brace)).strip();
            ResourceLocation type = ResourceLocation.tryParse(name);
            if (!name.equals("*") && (type == null || type.getPath().isEmpty())) return null;
            try {
                Rule rule = new Rule(type, brace < 0 ? null : TagParser.parseTag(line.substring(brace)));
                if (rules.contains(rule)) return null;
                rules.add(rule);
            } catch (CommandSyntaxException invalid) {
                return null;
            }
        }
        return new TargetRules(rules, lines);
    }

    public static boolean neutral(LivingEntity mob) {
        return mob instanceof NeutralMob || mob.getType() == EntityType.LLAMA
                || mob.getType() == EntityType.TRADER_LLAMA
                || mob.getType() == EntityType.DOLPHIN
                || mob.getType() == EntityType.PANDA;
    }

    public static boolean friendly(LivingEntity mob) {
        return !(mob instanceof Enemy) && mob.getType().getCategory() != MobCategory.MONSTER && !neutral(mob);
    }

    private static boolean hostile(ServerPlayer player, LivingEntity mob) {
        return player != null && (mob instanceof Mob m && m.getTarget() == player || mob instanceof NeutralMob n && n.isAngryAt(player));
    }

    // Vanilla does not serialize a mob's current target. Add observer-relative flags to the
    // temporary comparison tag only, without writing anything back to the mob.
    public boolean matches(ServerPlayer player, LivingEntity mob) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        CompoundTag data = null;
        for (Rule rule : rules) {
            if (rule.type != null && !rule.type.equals(id)) continue;
            if (rule.nbt == null) return true;
            if (rule.nbt.contains("GINeutral") && rule.nbt.getBoolean("GINeutral") != neutral(mob)) continue;
            if (rule.nbt.size() == 2 && rule.nbt.contains("GINeutral", net.minecraft.nbt.Tag.TAG_BYTE)
                    && rule.nbt.contains("GIHostile", net.minecraft.nbt.Tag.TAG_BYTE)) {
                if (rule.nbt.getBoolean("GIHostile") == hostile(player, mob)) return true;
                continue;
            }
            if (data == null) {
                data = mob.saveWithoutId(new CompoundTag());
                data.putBoolean("GINeutral", neutral(mob));
                data.putBoolean("GIHostile", hostile(player, mob));
                if (mob instanceof net.minecraft.world.entity.TamableAnimal pet) data.putBoolean("Tame", pet.isTame());
            }
            if (NbtUtils.compareNbt(rule.nbt, data, true)) return true;
        }
        return false;
    }
}
