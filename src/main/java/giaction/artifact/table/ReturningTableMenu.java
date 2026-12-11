package giaction.artifact.table;

import giaction.artifact.ArtifactData;
import giaction.artifact.ArtifactItem;
import giaction.artifact.ArtifactSlot;
import giaction.party.CharacterArtifacts;
import giaction.party.PartyCharacter;
import giaction.party.ServerParty;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.EnumMap;

public final class ReturningTableMenu extends AbstractContainerMenu {
    public static final int TOGGLE_STAGE = 0;
    public static final int ENHANCE = 1;
    public static final int CONFIRM_SALVAGE = 2;
    private static final int DRAG_MOVE_START = 3;
    private static final ArtifactSlot[] ARTIFACT_SLOTS = ArtifactSlot.values();
    private static final int TARGET = 0;
    private static final int EXPERIENCE = 1;
    private static final int FUNDS = 2;
    private static final int PLAYER_START = 3;
    private static final int HOTBAR_START = 30;
    private static final int PLAYER_END = 39;
    public static final int EQUIPMENT_X = -22;
    public static final int EQUIPMENT_Y = 7;
    private static final int SUBSTAT_MASK = 0x0f;

    private final ContainerLevelAccess access;
    private final SimpleContainer inputs = new SimpleContainer(3);
    private final SimpleContainer equipment = new SimpleContainer(ARTIFACT_SLOTS.length);
    private final DataSlot equipmentAvailable = DataSlot.standalone();
    private final DataSlot experienceLow = DataSlot.standalone();
    private final DataSlot experienceHigh = DataSlot.standalone();
    private final DataSlot fundsLow = DataSlot.standalone();
    private final DataSlot fundsHigh = DataSlot.standalone();
    private final DataSlot stage = DataSlot.standalone();
    private final DataSlot enhancement = DataSlot.standalone();
    private final ServerPlayer server;
    private boolean settling;

    public ReturningTableMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    ReturningTableMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(ReturningTable.MENU.get(), id);
        this.access = access;
        server = inventory.player instanceof ServerPlayer player ? player : null;
        addSlot(new Slot(inputs, TARGET, 11, 36) {
            @Override public boolean mayPlace(ItemStack stack) { return stack.getItem() instanceof ArtifactItem; }
            @Override public int getMaxStackSize() { return 1; }
        });
        addSlot(new Slot(inputs, EXPERIENCE, 83, 36) {
            @Override public boolean mayPlace(ItemStack stack) {
                return experienceUnits(stack) > 0 || stack.getItem() instanceof ArtifactItem;
            }
        });
        addSlot(new Slot(inputs, FUNDS, 167, 36) {
            @Override public boolean mayPlace(ItemStack stack) { return fundUnits(stack) > 0; }
        });
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, 44 + column * 18, 163 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 44 + column * 18, 221));
        }
        for (ArtifactSlot part : ARTIFACT_SLOTS) {
            int row = part.ordinal();
            addSlot(new Slot(equipment, row, EQUIPMENT_X, EQUIPMENT_Y + row * 18) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return isActive() && CharacterArtifacts.accepts(part, stack);
                }
                @Override public boolean mayPickup(Player player) { return isActive(); }
                @Override public boolean isActive() { return equipmentAvailable.get() != 0; }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        addDataSlot(experienceLow);
        addDataSlot(experienceHigh);
        addDataSlot(fundsLow);
        addDataSlot(fundsHigh);
        addDataSlot(stage);
        addDataSlot(enhancement);
        addDataSlot(equipmentAvailable);
        if (server != null) {
            var worn = ServerParty.returningEquipment(server);
            PartyCharacter owner = worn.character();
            if (owner != null) {
                for (ArtifactSlot part : ARTIFACT_SLOTS) {
                    equipment.setItem(part.ordinal(), worn.artifacts().artifact(owner, part));
                }
                equipmentAvailable.set(1);
                equipment.addListener(ignored -> saveEquipment(owner));
            }
            inputs.addListener(ignored -> settleInputs());
            updateBalance();
        }
    }

    private static int experienceUnits(ItemStack stack) {
        if (stack.is(Items.GOLD_NUGGET)) return 100;
        if (stack.is(Items.GOLD_INGOT)) return 900;
        if (stack.is(Items.GOLD_BLOCK)) return 8100;
        return 0;
    }

    private static int fundUnits(ItemStack stack) {
        if (stack.is(Items.EMERALD)) return 900;
        if (stack.is(Items.EMERALD_BLOCK)) return 8100;
        return 0;
    }

    public Slot equipmentSlot(ArtifactSlot part) {
        return getSlot(PLAYER_END + part.ordinal());
    }

    public static int dragMoveButton(Slot slot) {
        return DRAG_MOVE_START + slot.index;
    }

    private void saveEquipment(PartyCharacter owner) {
        var contents = new EnumMap<ArtifactSlot, ItemStack>(ArtifactSlot.class);
        for (ArtifactSlot part : ARTIFACT_SLOTS) {
            ItemStack stack = equipment.getItem(part.ordinal());
            if (stack.getItem() instanceof ArtifactItem artifact) {
                artifact.initialize(stack, ArtifactItem.CREATIVE_EXTRA_CHANCE, server.getRandom());
            }
            contents.put(part, stack);
        }
        ServerParty.saveReturningEquipment(server, owner, contents);
    }

    public int enhancementRevision() {
        return (enhancement.get() & 0xffff) >>> 4;
    }

    public int changedSubstatRows() {
        return enhancement.get() & SUBSTAT_MASK;
    }

    private void settleInputs() {
        if (settling || !stillValid(server)) {
            return;
        }
        settling = true;
        try {
            ItemStack target = inputs.getItem(TARGET);
            if (target.getItem() instanceof ArtifactItem item) {
                item.initialize(target, ArtifactItem.CREATIVE_EXTRA_CHANCE, server.getRandom());
            }
            ItemStack experience = inputs.getItem(EXPERIENCE);
            ItemStack funds = inputs.getItem(FUNDS);
            if (experience.getItem() instanceof ArtifactItem artifact) {
                ArtifactData data = artifact.initialize(experience, ArtifactItem.CREATIVE_EXTRA_CHANCE, server.getRandom());
                if (!needsSalvageConfirmation()) {
                    deposit(EXPERIENCE, data.salvageExperience(), data.refund());
                }
            } else if (experienceUnits(experience) > 0) {
                deposit(EXPERIENCE, experienceUnits(experience) * experience.getCount(), 0);
            }
            if (fundUnits(funds) > 0) {
                deposit(FUNDS, 0, fundUnits(funds) * funds.getCount());
            }
        } finally {
            settling = false;
        }
    }

    private void deposit(int slot, int experience, int funds) {
        ArtifactBalance balance = ArtifactBalance.forPlayer(server);
        ArtifactBalance.Amount current = balance.get(server);
        if (experience > ArtifactBalance.MAX_BALANCE - current.experience()
                || funds > ArtifactBalance.MAX_BALANCE - current.funds()) {
            return;
        }
        balance.set(server, new ArtifactBalance.Amount(current.experience() + experience, current.funds() + funds, current.ore()));
        inputs.setItem(slot, ItemStack.EMPTY);
        updateBalance();
    }

    @Override
    public void broadcastChanges() {
        if (server != null) {
            updateBalance();
        }
        super.broadcastChanges();
    }

    private void updateBalance() {
        ArtifactBalance.Amount value = ArtifactBalance.forPlayer(server).get(server);
        experienceLow.set(value.experience() & 0xffff);
        experienceHigh.set(value.experience() >>> 16);
        fundsLow.set(value.funds() & 0xffff);
        fundsHigh.set(value.funds() >>> 16);
    }

    public int experience() {
        return (experienceHigh.get() << 16) | (experienceLow.get() & 0xffff);
    }

    public int funds() {
        return (fundsHigh.get() << 16) | (fundsLow.get() & 0xffff);
    }

    public boolean nextStage() {
        return stage.get() != 0;
    }

    public ArtifactData targetData() {
        ItemStack stack = getSlot(TARGET).getItem();
        return stack.getItem() instanceof ArtifactItem artifact ? artifact.data(stack) : null;
    }

    public boolean needsSalvageConfirmation() {
        ItemStack stack = getSlot(EXPERIENCE).getItem();
        if (!(stack.getItem() instanceof ArtifactItem artifact)) {
            return false;
        }
        ArtifactData data = artifact.data(stack);
        return ArtifactItem.locked(stack) || (data != null && data.level() > 0);
    }

    public static int affordableLevel(ArtifactData data, boolean stage, int available) {
        int level = data.level();
        int limit = data.levelTarget(stage);
        while (level < limit && available >= ArtifactData.cost(level + 1)) {
            available -= ArtifactData.cost(++level);
        }
        return level;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (server == null || player != server || !stillValid(player)) {
            return false;
        }
        if (id >= DRAG_MOVE_START && id - DRAG_MOVE_START < slots.size()) {
            if (quickMoveStack(player, id - DRAG_MOVE_START, true).isEmpty()) {
                return false;
            }
            broadcastChanges();
            return true;
        }
        switch (id) {
            case TOGGLE_STAGE -> stage.set(nextStage() ? 0 : 1);
            case ENHANCE -> enhance();
            case CONFIRM_SALVAGE -> {
                if (needsSalvageConfirmation()) {
                    ItemStack stack = inputs.getItem(EXPERIENCE);
                    ArtifactItem artifact = (ArtifactItem) stack.getItem();
                    ArtifactData data = artifact.initialize(stack, ArtifactItem.CREATIVE_EXTRA_CHANCE, server.getRandom());
                    deposit(EXPERIENCE, data.salvageExperience(), data.refund());
                }
            }
            default -> { return false; }
        }
        updateBalance();
        broadcastChanges();
        return true;
    }

    private void enhance() {
        ArtifactData data = targetData();
        if (data == null) {
            return;
        }
        ArtifactBalance balance = ArtifactBalance.forPlayer(server);
        ArtifactBalance.Amount current = balance.get(server);
        int end = affordableLevel(data, nextStage(), current.available());
        if (end == data.level()) {
            return;
        }
        int spent = 0;
        for (int level = data.level() + 1; level <= end; level++) {
            spent += ArtifactData.cost(level);
        }
        balance.set(server, new ArtifactBalance.Amount(current.experience() - spent, current.funds() - spent, current.ore()));
        ArtifactData before = data;
        while (data.level() < end) {
            data = data.advance(server.getRandom());
        }
        data.write(inputs.getItem(TARGET));
        inputs.setChanged();
        // Keep the sequence and changed rows in the same 16-bit container update.
        int revision = (enhancementRevision() + 1) & 0x0fff;
        enhancement.set((revision << 4) | changedRows(before, data));
    }

    private static int changedRows(ArtifactData before, ArtifactData after) {
        int changed = 0;
        for (int index = 0; index < after.unlocked(); index++) {
            if (index >= before.unlocked()
                    || after.substats().get(index).upgrades() > before.substats().get(index).upgrades()) {
                changed |= 1 << index;
            }
        }
        return changed;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ReturningTable.BLOCK.get());
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (server != null) {
            settling = true;
            clearContainer(player, inputs);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return quickMoveStack(player, index, false);
    }

    private ItemStack quickMoveStack(Player player, int index, boolean dragging) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < PLAYER_START) {
            if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, true)) return ItemStack.EMPTY;
        } else if (index >= PLAYER_END) {
            if (!moveItemStackTo(stack, TARGET, TARGET + 1, false)) return ItemStack.EMPTY;
        } else if (experienceUnits(stack) > 0) {
            if (!depositQuickMove(stack, EXPERIENCE)) return ItemStack.EMPTY;
        } else if (fundUnits(stack) > 0) {
            if (!depositQuickMove(stack, FUNDS)) return ItemStack.EMPTY;
        } else if (stack.getItem() instanceof ArtifactItem artifact) {
            if (!getSlot(TARGET).hasItem()) {
                if (!moveItemStackTo(stack, TARGET, TARGET + 1, false)) return ItemStack.EMPTY;
            } else if ((dragging && artifact.rarity(stack) >= 4) || !depositQuickMove(stack, EXPERIENCE)) {
                return ItemStack.EMPTY;
            }
        } else if (index < HOTBAR_START) {
            if (!moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    private boolean depositQuickMove(ItemStack stack, int destination) {
        // These items may become balances immediately. The server resolves the resulting input slot.
        return server != null && moveItemStackTo(stack, destination, destination + 1, false);
    }
}
