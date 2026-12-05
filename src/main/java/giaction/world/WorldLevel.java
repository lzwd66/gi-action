package giaction.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;

public final class WorldLevel extends SavedData {
    public static final int MIN = 1;
    public static final int MAX = 9;
    private static final String DATA_NAME = "giaction_world_level";
    private static final String LEVEL_TAG = "Level";

    private int value = MIN;

    public static WorldLevel get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WorldLevel::load, WorldLevel::new, DATA_NAME);
    }

    public int value() {
        return value;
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
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt(LEVEL_TAG, value);
        return tag;
    }
}
