package giaction.artifact.table;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

public final class ArtifactBalance extends SavedData {
    static final int MAX_BALANCE = 999_999_999;
    private final CompoundTag accounts;

    private ArtifactBalance(CompoundTag accounts) {
        this.accounts = accounts;
    }

    static ArtifactBalance forPlayer(ServerPlayer player) {
        return player.server.overworld().getDataStorage().computeIfAbsent(
                tag -> new ArtifactBalance(tag.getCompound("Accounts")),
                () -> new ArtifactBalance(new CompoundTag()), "giaction_artifact_balances");
    }

    Amount get(ServerPlayer player) {
        CompoundTag account = accounts.getCompound(player.getUUID().toString());
        return new Amount(clamp(account.getInt("Experience")), clamp(account.getInt("Funds")), clamp(account.getInt("Ore")));
    }

    public static int funds(ServerPlayer player) {
        return forPlayer(player).get(player).funds();
    }

    public static boolean spendFunds(ServerPlayer player, int funds) {
        ArtifactBalance balance = forPlayer(player);
        Amount current = balance.get(player);
        if (funds < 0 || current.funds() < funds) {
            return false;
        }
        balance.set(player, new Amount(current.experience(), current.funds() - funds, current.ore()));
        return true;
    }

    public static int ore(ServerPlayer player) {
        return forPlayer(player).get(player).ore();
    }

    public static boolean spendWeaponUpgrade(ServerPlayer player, int ore, int funds) {
        ArtifactBalance balance = forPlayer(player);
        Amount current = balance.get(player);
        if (ore < 0 || funds < 0 || current.ore() < ore || current.funds() < funds) {
            return false;
        }
        balance.set(player, new Amount(current.experience(), current.funds() - funds, current.ore() - ore));
        return true;
    }

    public static int redeemOre(ServerPlayer player, int points, int count) {
        ArtifactBalance balance = forPlayer(player);
        Amount current = balance.get(player);
        int redeemed = Math.min(count, (MAX_BALANCE - current.ore()) / points);
        if (redeemed > 0) {
            balance.set(player, new Amount(current.experience(), current.funds(), current.ore() + redeemed * points));
        }
        return redeemed;
    }

    private static int clamp(int amount) {
        return Math.max(0, Math.min(amount, MAX_BALANCE));
    }

    void set(ServerPlayer player, Amount amount) {
        CompoundTag account = new CompoundTag();
        account.putInt("Experience", amount.experience);
        account.putInt("Funds", amount.funds);
        account.putInt("Ore", amount.ore);
        accounts.put(player.getUUID().toString(), account);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.put("Accounts", accounts.copy());
        return tag;
    }

    record Amount(int experience, int funds, int ore) {
        int available() {
            return Math.min(experience, funds);
        }
    }
}
