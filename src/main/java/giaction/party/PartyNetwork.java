package giaction.party;

import giaction.GIAction;
import giaction.artifact.ArtifactSlot;
import giaction.client.ClientPartyState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.UUID;

public final class PartyNetwork {
    private static final String VERSION = "14";
    public static final int ARTIFACT_REJECTED = -2;
    public static final int ARTIFACT_INVENTORY_FULL = -3;
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "party"), () -> VERSION,
            VERSION::equals, VERSION::equals);
    private static int nextRequestId;

    private PartyNetwork() {}

    private static ServerPlayer sender(ServerPlayer player) {
        return PartyDeath.down(player) ? null : player;
    }

    public static void register() {
        CHANNEL.messageBuilder(Mode.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> buffer.writeBoolean(message.active))
                .decoder(buffer -> new Mode(buffer.readBoolean()))
                .consumerMainThread((message, context) ->
                        ServerParty.setMode(sender(context.get().getSender()), message.active))
                .add();
        CHANNEL.messageBuilder(Select.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> buffer.writeByte(message.slot))
                .decoder(buffer -> new Select(buffer.readUnsignedByte()))
                .consumerMainThread((message, context) ->
                        ServerParty.select(sender(context.get().getSender()), message.slot))
                .add();
        CHANNEL.messageBuilder(Edit.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> {
                    buffer.writeByte(message.slot);
                    buffer.writeEnum(message.choice);
                })
                .decoder(buffer -> new Edit(buffer.readUnsignedByte(), buffer.readEnum(PartyCharacter.class)))
                .consumerMainThread((message, context) ->
                        ServerParty.edit(sender(context.get().getSender()), message.slot, message.choice))
                .add();
        CHANNEL.messageBuilder(Roster.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((roster, buffer) -> {
                    var message=roster.party;
                    buffer.writeCollection(message.members(), FriendlyByteBuf::writeEnum);
                    buffer.writeNullable(message.selected(), FriendlyByteBuf::writeEnum);
                    buffer.writeNbt(message.levels().save());
                    buffer.writeNbt(message.weapons().save());
                    buffer.writeNbt(message.artifacts().save());
                    for (float ratio:roster.ratios) buffer.writeFloat(ratio);
                })
                .decoder(buffer -> {
                    var party=new PartyConfiguration(buffer.readList(bytes -> bytes.readEnum(PartyCharacter.class)),
                        buffer.readNullable(bytes -> bytes.readEnum(PartyCharacter.class)),
                        CharacterLevels.load(java.util.Objects.requireNonNull(buffer.readNbt())),
                        new CharacterWeapons(java.util.Objects.requireNonNull(buffer.readNbt())),
                        new CharacterArtifacts(java.util.Objects.requireNonNull(buffer.readNbt())));
                    float[] ratios=new float[party.members().size()];
                    for (int i=0;i<ratios.length;i++) ratios[i]=buffer.readFloat();
                    return new Roster(party,ratios);
                })
                .consumerMainThread((message, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClientPartyState.receive(message.party,message.ratios)))
                .add();
        CHANNEL.messageBuilder(Appearance.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> {
                    buffer.writeUUID(message.player);
                    buffer.writeNullable(message.character, FriendlyByteBuf::writeEnum);
                })
                .decoder(buffer -> new Appearance(buffer.readUUID(),
                        buffer.readNullable(bytes -> bytes.readEnum(PartyCharacter.class))))
                .consumerMainThread((message, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClientPartyState.receiveAppearance(message.player, message.character)))
                .add();
        CHANNEL.messageBuilder(CharacterAction.class, 5, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> {
                    buffer.writeNullable(message.character, FriendlyByteBuf::writeEnum);
                    buffer.writeVarInt(message.units);
                })
                .decoder(buffer -> new CharacterAction(buffer.readNullable(bytes -> bytes.readEnum(PartyCharacter.class)),
                        buffer.readVarInt()))
                .consumerMainThread((message, context) ->
                        ServerParty.characterAction(sender(context.get().getSender()), message.character, message.units))
                .add();
        CHANNEL.messageBuilder(CharacterBalance.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> {
                    buffer.writeVarInt(message.funds);
                    buffer.writeVarInt(message.experience);
                })
                .decoder(buffer -> new CharacterBalance(buffer.readVarInt(), buffer.readVarInt()))
                .consumerMainThread((message, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClientPartyState.receiveCharacterBalance(message.funds, message.experience)))
                .add();
        CHANNEL.messageBuilder(WeaponRequest.class, 7, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> {
                    buffer.writeEnum(message.character);
                    buffer.writeEnum(message.action);
                    buffer.writeVarInt(message.id);
                    buffer.writeVarInt(message.slot);
                    buffer.writeVarInt(message.value);
                    buffer.writeItem(message.expected);
                })
                .decoder(buffer -> new WeaponRequest(buffer.readEnum(PartyCharacter.class), buffer.readEnum(WeaponAction.class),
                        buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readItem()))
                .consumerMainThread((message, context) -> ServerParty.weaponAction(sender(context.get().getSender()),
                        message.character, message.action, message.id, message.slot, message.value, message.expected))
                .add();
        CHANNEL.messageBuilder(WeaponBalance.class, 8, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> {
                    buffer.writeVarInt(message.id);
                    buffer.writeVarInt(message.ore);
                    buffer.writeVarInt(message.funds);
                    buffer.writeItem(message.weapon);
                })
                .decoder(buffer -> new WeaponBalance(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readItem()))
                .consumerMainThread((message, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClientPartyState.receiveWeaponBalance(message.id, message.ore, message.funds, message.weapon)))
                .add();
        CHANNEL.messageBuilder(ArtifactRequest.class, 9, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> {
                    buffer.writeVarInt(message.id);
                    buffer.writeEnum(message.character);
                    buffer.writeEnum(message.slot);
                    buffer.writeVarInt(message.inventorySlot);
                    buffer.writeItem(message.inventoryItem);
                    buffer.writeItem(message.equippedItem);
                })
                .decoder(buffer -> new ArtifactRequest(buffer.readVarInt(), buffer.readEnum(PartyCharacter.class),
                        buffer.readEnum(ArtifactSlot.class), buffer.readVarInt(), buffer.readItem(), buffer.readItem()))
                .consumerMainThread((message, context) -> ServerParty.artifactAction(sender(context.get().getSender()), message.id,
                        message.character, message.slot, message.inventorySlot, message.inventoryItem, message.equippedItem))
                .add();
        CHANNEL.messageBuilder(ArtifactResult.class, 10, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> {
                    buffer.writeVarInt(message.id);
                    buffer.writeVarInt(message.returnedSlot);
                })
                .decoder(buffer -> new ArtifactResult(buffer.readVarInt(), buffer.readVarInt()))
                .consumerMainThread((message, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClientPartyState.receiveArtifactResult(message.id, message.returnedSlot)))
                .add();
        CHANNEL.messageBuilder(CharacterVitals.class, 11, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> {
                    buffer.writeFloat(message.health);
                    buffer.writeVarInt(message.food);
                    buffer.writeFloat(message.saturation);
                })
                .decoder(buffer -> new CharacterVitals(buffer.readFloat(), buffer.readVarInt(), buffer.readFloat()))
                .consumerMainThread((message, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClientPartyState.receiveCharacterVitals(message.health, message.food, message.saturation)))
                .add();
        CHANNEL.messageBuilder(Activation.class, 13, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> {
                    buffer.writeEnum(message.owner);
                    buffer.writeByte(message.number);
                })
                .decoder(buffer -> new Activation(buffer.readEnum(PartyCharacter.class), buffer.readUnsignedByte()))
                .consumerMainThread((message, context) ->
                        ServerParty.activate(sender(context.get().getSender()), message.owner, message.number))
                .add();
        CHANNEL.messageBuilder(TalentUpgrade.class, 12, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> {
                    buffer.writeEnum(message.character);
                    buffer.writeUtf(message.talent, 64);
                    buffer.writeByte(message.level);
                })
                .decoder(buffer -> new TalentUpgrade(buffer.readEnum(PartyCharacter.class), buffer.readUtf(64), buffer.readUnsignedByte()))
                .consumerMainThread((message, context) ->
                        ServerParty.upgradeTalent(sender(context.get().getSender()), message.character, message.talent, message.level))
                .add();
    }

    private record Activation(PartyCharacter owner, int number) {}

    public static void activate(PartyCharacter character, int number) {
        CHANNEL.sendToServer(new Activation(character, number));
    }

    private record TalentUpgrade(PartyCharacter character, String talent, int level) {}

    public static void upgradeTalent(PartyCharacter character, String talent, int level) {
        CHANNEL.sendToServer(new TalentUpgrade(character, talent, level));
    }

    public static void setMode(boolean active) {
        CHANNEL.sendToServer(new Mode(active));
    }

    public static void select(int slot) {
        CHANNEL.sendToServer(new Select(slot));
    }

    public static void edit(int slot, PartyCharacter choice) {
        CHANNEL.sendToServer(new Edit(slot, choice));
    }

    public static void characterAction(PartyCharacter character, int units) {
        CHANNEL.sendToServer(new CharacterAction(character, units));
    }

    public static int weaponAction(PartyCharacter character, WeaponAction action, int slot, int value, ItemStack expected) {
        int id = ++nextRequestId;
        CHANNEL.sendToServer(new WeaponRequest(character, action, id, slot, value, expected.copy()));
        return id;
    }

    public static int artifactAction(PartyCharacter character, ArtifactSlot slot, int inventorySlot,
                                     ItemStack inventoryItem, ItemStack equippedItem) {
        int id = ++nextRequestId;
        CHANNEL.sendToServer(new ArtifactRequest(id, character, slot, inventorySlot,
                inventoryItem.copy(), equippedItem.copy()));
        return id;
    }

    static void sendArtifactResult(ServerPlayer player, int id, int returnedSlot) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ArtifactResult(id, returnedSlot));
    }

    static void sendWeaponBalance(ServerPlayer player, int id, int ore, int funds, ItemStack weapon) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new WeaponBalance(id, ore, funds, weapon.copy()));
    }

    static void sendCharacterBalance(ServerPlayer player, int funds, int experience) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CharacterBalance(funds, experience));
    }

    private record Roster(PartyConfiguration party,float[] ratios) {}

    static void sendParty(ServerPlayer player, PartyConfiguration party) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Roster(party,PartyHealth.ratios(player,party)));
    }

    static void sendCharacterVitals(ServerPlayer player) {
        var food = player.getFoodData();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new CharacterVitals(player.getHealth(), food.getFoodLevel(), food.getSaturationLevel()));
    }

    static void broadcastAppearance(ServerPlayer player, PartyCharacter character) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new Appearance(player.getUUID(), character));
    }

    static void sendAppearance(ServerPlayer observer, ServerPlayer player, PartyCharacter character) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> observer), new Appearance(player.getUUID(), character));
    }

    private record Mode(boolean active) {}
    private record Select(int slot) {}
    private record Edit(int slot, PartyCharacter choice) {}
    private record Appearance(UUID player, PartyCharacter character) {}
    private record CharacterAction(PartyCharacter character, int units) {}
    private record CharacterBalance(int funds, int experience) {}
    private record CharacterVitals(float health, int food, float saturation) {}
    public enum WeaponAction { BALANCE, EQUIP, UPGRADE, ASCEND }
    private record WeaponRequest(PartyCharacter character, WeaponAction action, int id, int slot, int value, ItemStack expected) {}
    private record WeaponBalance(int id, int ore, int funds, ItemStack weapon) {}
    private record ArtifactRequest(int id, PartyCharacter character, ArtifactSlot slot, int inventorySlot,
                                   ItemStack inventoryItem, ItemStack equippedItem) {}
    private record ArtifactResult(int id, int returnedSlot) {}
}
