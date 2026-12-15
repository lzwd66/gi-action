package giaction.world;

import giaction.world.TargetRules.Group;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.saveddata.SavedData;

public final class WorldLevel extends SavedData {
    public static final int MIN = 1;
    public static final int MAX = 9;
    private static final String DATA_NAME = "giaction_world_level";
    private static final String LEVEL_TAG = "Level";
    private static final String UNCLIMBABLE_TAG = "Unclimbable";
    public static final List<ResourceLocation> DEFAULT_UNCLIMBABLE = List.of(
            ResourceLocation.withDefaultNamespace("packed_ice"), ResourceLocation.withDefaultNamespace("blue_ice"));

    private TargetRules immune = TargetRules.parse(TargetRules.IMMUNE);
    private TargetRules noLock = TargetRules.parse(TargetRules.NO_LOCK);
    private TargetRules protectedMobs = TargetRules.parse(TargetRules.PROTECTED);

    public TargetRules rules(Group group) {
        return switch (group) { case ATTACK -> protectedMobs; case FREEZE -> immune; case LOCK -> noLock; };
    }

    boolean setRules(Group group, List<String> lines) {
        var parsed = TargetRules.parse(lines);
        if (parsed == null) return false;
        if (group == Group.FREEZE) immune = parsed;
        else if (group == Group.ATTACK) protectedMobs = parsed;
        else noLock = parsed;
        setDirty();
        return true;
    }

    private int value = MIN;
    private final Set<ResourceLocation> unclimbable = new LinkedHashSet<>(DEFAULT_UNCLIMBABLE);

    public static WorldLevel get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WorldLevel::load, WorldLevel::new, DATA_NAME);
    }

    public int value() {
        return value;
    }

    public boolean isUnclimbable(ResourceLocation block) {
        return unclimbable.contains(block);
    }

    List<ResourceLocation> unclimbable() {
        return List.copyOf(unclimbable);
    }

    boolean setUnclimbable(Collection<ResourceLocation> blocks) {
        var updated = new LinkedHashSet<>(blocks);
        if (List.copyOf(unclimbable).equals(List.copyOf(updated))) {
            return false;
        }
        unclimbable.clear();
        unclimbable.addAll(updated);
        setDirty();
        return true;
    }

    boolean set(int level) {
        if (level < MIN || level > MAX || level == value) {
            return false;
        }
        value = level;
        setDirty();
        return true;
    }

    private static WorldLevel load(CompoundTag tag) {
        WorldLevel data = new WorldLevel();
        data.value = Mth.clamp(tag.getInt(LEVEL_TAG), MIN, MAX);
        data.unclimbable.clear();
        ListTag entries = tag.getList(UNCLIMBABLE_TAG, Tag.TAG_STRING);
        for (int i = 0; i < entries.size(); i++) {
            ResourceLocation id = ResourceLocation.tryParse(entries.getString(i));
            if (id != null) {
                data.unclimbable.add(id);
            }
        }
        for (Group group : Group.values()) {
            String key = group.key;
            if (tag.contains(key, Tag.TAG_LIST)) {
                data.setRules(group, tag.getList(key, Tag.TAG_STRING).stream().map(Tag::getAsString).toList());
            }
        }
        if (!tag.contains("Unfreezable") && !data.protectedMobs.lines().contains("minecraft:player")) {
            var migrated = new java.util.ArrayList<>(data.protectedMobs.lines());
            migrated.add("minecraft:player");
            data.setRules(Group.ATTACK, migrated);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt(LEVEL_TAG, value);
        ListTag entries = new ListTag();
        unclimbable.forEach(id -> entries.add(StringTag.valueOf(id.toString())));
        tag.put(UNCLIMBABLE_TAG, entries);
        for (Group group : Group.values()) {
            var list = new ListTag();
            rules(group).lines().forEach(line -> list.add(StringTag.valueOf(line)));
            tag.put(group.key, list);
        }
        return tag;
    }
}
