package giaction.party;

import giaction.character.traveler_light.TravelerCombat;
import giaction.GIAction;
import giaction.artifact.ArtifactItem;
import giaction.artifact.ArtifactSlot;
import giaction.artifact.ArtifactStat;
import giaction.artifact.table.ArtifactBalance;
import giaction.interaction.InteractionNetwork;
import giaction.movement.ServerActionMotion;
import giaction.weapon.WeaponProgress;
import giaction.world.HealthUnits;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class ServerParty {
    private static final String DATA_KEY = "GIActionParty";
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final UUID CHARACTER_HEALTH = UUID.fromString("552e1afb-f634-4928-b3de-f8a93805beef");

    private ServerParty() {}

    static void setMode(ServerPlayer player, boolean active) {
        if (player == null) {
            return;
        }
        if (PartyDeath.down(player)) return;
        ServerActionMotion.setActive(player, active);
        if (!active) {
            giaction.element.Crystals.clearShield(player);
            InteractionNetwork.clear(player);
        }
        if (active) {
            Session session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new Session(load(player)));
            if (!PartyHealth.alive(player, session.party.selected())) {
                var living=PartyHealth.firstAlive(player,session.party);
                if (living==null) {
                    ServerActionMotion.setActive(player,false);
                    SESSIONS.remove(player.getUUID());
                    return;
                }
                session.party=living;
            }
            save(player, session.party);
            applyCharacterHealth(player, session.party);
            PartyNetwork.sendParty(player, session.party);
            giaction.element.ElementCombat.sync(player);
            PartyNetwork.broadcastAppearance(player, session.party.selected());
        } else {
            Session session = SESSIONS.remove(player.getUUID());
            if (session != null) {
                if (player.isAlive()) applyTravelerHealth(player, session.party);
                PartyNetwork.broadcastAppearance(player, null);
            }
        }
    }

    public static giaction.weapon.WeaponDefinition.Type weaponType(ServerPlayer player) {
        var party = session(player).party;
        return WeaponProgress.of(party.weapons().weapon(party.selected())).definition().type();
    }

    public static PartyConfiguration combatParty(ServerPlayer player) {
        var session = session(player);
        return session == null ? load(player) : session.party;
    }

    public static int swordTier(ServerPlayer player) {
        var party = session(player).party;
        var weapon = party.weapons().weapon(party.selected());
        return WeaponProgress.of(weapon).definition().rarity();
    }

    public static boolean hasSwordCommon1(ServerPlayer player) {
        Session session = session(player);
        return session != null && session.party.selected() != null && session.party.selected().kit().swordCommon1() != null;
    }

    public static void select(ServerPlayer player, int slot) {
        if (player == null || PartyDeath.down(player) || giaction.element.Reactions.frozen(player) || TravelerCombat.bufferSwitch(player,slot)) return;
        Session session = session(player);
        if (session == null || !player.isAlive()) {
            return;
        }
        long now = player.level().getGameTime() * 50;
        if (now < session.switchReadyAt) {
            return;
        }
        PartyConfiguration next = session.party.select(slot);
        if (PartyHealth.alive(player,next.selected()) && update(player, session, next)) {
            session.switchReadyAt = now + PartyConfiguration.SWITCH_COOLDOWN_MS;
            spawnSwitchParticles(player, next.selected());
        }
    }

    static void edit(ServerPlayer player, int slot, PartyCharacter choice) {
        Session session = session(player);
        if (session != null && (!player.isAlive() || TravelerCombat.locked(player) || giaction.element.Reactions.frozen(player) || !update(player, session, session.party.edit(slot, choice)))) {
            PartyNetwork.sendParty(player, session.party);
        }
    }

    static void collectStella(ServerPlayer player, PartyCharacter owner, int count) {
        var session = session(player);
        var party = session == null ? load(player) : session.party;
        updateLevels(player, session, party, party.levels().collect(owner, count));
    }

    static void activate(ServerPlayer player, PartyCharacter character, int number) {
        var session = session(player);
        if (session == null || !player.isAlive() || player.isSpectator()) return;
        updateLevels(player, session, session.party, session.party.levels().activate(character, number));
    }

    static void characterAction(ServerPlayer player, PartyCharacter character, int units) {
        Session session = session(player);
        if (session == null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        if (character != null && session.party.levels().owns(character)) {
            CharacterProgress progress = session.party.levels().progress(character);
            CharacterProgress next = progress;
            if (units == -1 && progress.stellaCost() > 0) {
                updateLevels(player, session, session.party, session.party.levels().transcend(character));
            } else if (units == -1 && progress.canAscend()) {
                var costs = CharacterMaterials.costs(progress);
                if (costs.stream().allMatch(cost -> cost.owned(player.getInventory()) >= cost.amount())) {
                    costs.forEach(cost -> cost.consume(player.getInventory()));
                    player.getInventory().setChanged();
                    player.inventoryMenu.broadcastChanges();
                    next = progress.ascend();
                }
            } else if (units > 0 && progress.canGainExperience()) {
                long xp = (long) units * CharacterProgress.UNIT;
                long funds = (long) units * CharacterProgress.FUNDS_PER_UNIT;
                if (xp <= VanillaExperience.available(player) && funds <= Integer.MAX_VALUE
                        && ArtifactBalance.spendFunds(player, (int) funds)) {
                    VanillaExperience.spend(player, (int) xp);
                    next = progress.gain((int) xp);
                }
            }
            if (next != progress) updateLevels(player, session, session.party, session.party.levels().with(character, next));
        }
        PartyNetwork.sendCharacterBalance(player, ArtifactBalance.funds(player), VanillaExperience.available(player));
    }

    static void upgradeTalent(ServerPlayer player, PartyCharacter character, String talentId, int expectedLevel) {
        var talent = character.kit().talents().stream().filter(t -> t.id().equals(talentId)).findFirst().orElse(null);
        if (talent == null || !talent.upgradable()) return;
        Session session = session(player);
        if (session == null) {
            return;
        }
        var levels = session.party.levels();
        int current = levels.talent(character, talent);
        var price = character.kit().upgradeFrom(current);
        if (player.isAlive() && !player.isSpectator() && player.containerMenu == player.inventoryMenu
                && levels.owns(character) && current == expectedLevel && price != null
                && levels.progress(character).ascension() >= price.ascension()) {
            var costs = price.items();
            var inventory = player.getInventory();
            if (costs.stream().allMatch(cost -> cost.owned(inventory) >= cost.amount())
                    && ArtifactBalance.spendFunds(player, price.funds())) {
                costs.forEach(cost -> cost.consume(inventory));
                inventory.setChanged();
                player.inventoryMenu.broadcastChanges();
                updateLevels(player, session, session.party, levels.upgrade(character, talent));
            }
        }
        PartyNetwork.sendCharacterBalance(player, ArtifactBalance.funds(player), VanillaExperience.available(player));
    }

    static void weaponAction(ServerPlayer player, PartyCharacter character, PartyNetwork.WeaponAction action,
                             int requestId, int slot, int value, ItemStack expected) {
        Session session = session(player);
        if (session == null) {
            return;
        }
        ItemStack result = ItemStack.EMPTY;
        if (player.isAlive() && !player.isSpectator() && session.party.levels().owns(character)
                && action != PartyNetwork.WeaponAction.BALANCE) {
            result = changeWeapon(player, session, character, action, slot, value, expected);
        }
        PartyNetwork.sendWeaponBalance(player, requestId, ArtifactBalance.ore(player), ArtifactBalance.funds(player), result);
    }

    static void artifactAction(ServerPlayer player, int requestId, PartyCharacter character, ArtifactSlot slot,
                               int inventorySlot, ItemStack expectedInventory, ItemStack expectedEquipped) {
        Session session = session(player);
        if (session == null) {
            return;
        }
        int returnedSlot = player.isAlive() && !player.isSpectator() && player.containerMenu == player.inventoryMenu
                && session.party.levels().owns(character)
                ? changeArtifact(player, session, character, slot, inventorySlot, expectedInventory, expectedEquipped)
                : PartyNetwork.ARTIFACT_REJECTED;
        PartyNetwork.sendArtifactResult(player, requestId, returnedSlot);
    }

    public static ReturningEquipment returningEquipment(ServerPlayer player) {
        Session session = session(player);
        PartyConfiguration party = session == null ? load(player) : session.party;
        PartyCharacter owner = session == null ? PartyCharacter.TRAVELER_LIGHT : party.selected();
        return new ReturningEquipment(owner != null && party.levels().owns(owner) ? owner : null, party.artifacts());
    }

    public static void saveReturningEquipment(ServerPlayer player, PartyCharacter owner, Map<ArtifactSlot, ItemStack> slots) {
        Session session = session(player);
        PartyConfiguration party = session == null ? load(player) : session.party;
        if (!party.levels().owns(owner)) {
            return;
        }
        CharacterArtifacts artifacts = party.artifacts();
        for (var entry : slots.entrySet()) {
            ArtifactSlot slot = entry.getKey();
            ItemStack stack = entry.getValue();
            if (!ItemStack.matches(artifacts.artifact(owner, slot), stack)
                    && (stack.isEmpty() || CharacterArtifacts.accepts(slot, stack))) {
                artifacts = artifacts.with(owner, slot, stack);
            }
        }
        if (artifacts == party.artifacts()) {
            return;
        }
        var next = new PartyConfiguration(party.members(), party.selected(), party.levels(), party.weapons(), artifacts);
        if (session != null) {
            update(player, session, next);
        } else {
            save(player, next);
            if (hasCharacterHealth(player)) {
                applyTravelerHealth(player, next);
            }
        }
    }

    public record ReturningEquipment(PartyCharacter character, CharacterArtifacts artifacts) {}

    private static int changeArtifact(ServerPlayer player, Session session, PartyCharacter character,
                                      ArtifactSlot slot, int inventorySlot, ItemStack expectedInventory,
                                      ItemStack expectedEquipped) {
        var party = session.party;
        var inventory = player.getInventory();
        ItemStack equipped = party.artifacts().artifact(character, slot);
        if (!ItemStack.matches(equipped, expectedEquipped)) {
            return PartyNetwork.ARTIFACT_REJECTED;
        }
        ItemStack replacement;
        int returnedSlot = -1;
        if (inventorySlot == CharacterArtifacts.UNEQUIP) {
            if (equipped.isEmpty()) {
                return PartyNetwork.ARTIFACT_REJECTED;
            }
            returnedSlot = inventory.getFreeSlot();
            if (returnedSlot < 0) {
                return PartyNetwork.ARTIFACT_INVENTORY_FULL;
            }
            inventory.setItem(returnedSlot, equipped);
            replacement = ItemStack.EMPTY;
        } else {
            if (inventorySlot < 0 || inventorySlot >= inventory.items.size()) {
                return PartyNetwork.ARTIFACT_REJECTED;
            }
            ItemStack candidate = inventory.getItem(inventorySlot);
            if (!CharacterArtifacts.accepts(slot, candidate) || !ItemStack.matches(candidate, expectedInventory)) {
                return PartyNetwork.ARTIFACT_REJECTED;
            }
            replacement = candidate.copy();
            ((ArtifactItem) replacement.getItem()).initialize(replacement, ArtifactItem.CREATIVE_EXTRA_CHANCE,
                    player.getRandom());
            inventory.setItem(inventorySlot, equipped);
        }
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
        update(player, session, new PartyConfiguration(party.members(), party.selected(), party.levels(),
                party.weapons(), party.artifacts().with(character, slot, replacement)));
        return returnedSlot;
    }

    private static ItemStack changeWeapon(ServerPlayer player, Session session, PartyCharacter character,
                                          PartyNetwork.WeaponAction action, int slot, int value, ItemStack expected) {
        var party = session.party;
        var inventory = player.getInventory();
        boolean equipped = slot == CharacterWeapons.EQUIPPED_SLOT;
        if (slot < CharacterWeapons.EQUIPPED_SLOT || slot >= inventory.items.size()
                || equipped && action == PartyNetwork.WeaponAction.EQUIP) {
            return ItemStack.EMPTY;
        }
        ItemStack current = equipped ? party.weapons().weapon(character) : inventory.getItem(slot);
        if (!CharacterWeapons.accepts(character, current) || !CharacterWeapons.matches(current, expected)) {
            return ItemStack.EMPTY;
        }
        ItemStack replacement = current.copy();
        if (action == PartyNetwork.WeaponAction.EQUIP) {
            inventory.setItem(slot, party.weapons().weapon(character));
        } else {
            var progress = WeaponProgress.of(current);
            WeaponProgress upgraded;
            if (action == PartyNetwork.WeaponAction.ASCEND && progress.canAscend()) {
                var costs = CharacterMaterials.weaponCosts(progress.definition().rarity(), progress.ascension());
                if (costs.isEmpty() || costs.stream().anyMatch(cost -> cost.owned(inventory) < cost.amount())) {
                    return ItemStack.EMPTY;
                }
                costs.forEach(cost -> cost.consume(inventory));
                upgraded = progress.ascend();
            } else if (action == PartyNetwork.WeaponAction.UPGRADE && value > 0 && value <= progress.availableLevels()) {
                int ore = value * progress.experiencePerLevel();
                if (!ArtifactBalance.spendWeaponUpgrade(player, ore, progress.fundsFor(ore))) {
                    return ItemStack.EMPTY;
                }
                upgraded = progress.advance(value);
            } else {
                return ItemStack.EMPTY;
            }
            upgraded.write(replacement);
            if (!equipped) {
                inventory.setItem(slot, replacement);
            }
        }
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
        if (equipped || action == PartyNetwork.WeaponAction.EQUIP) {
            update(player, session, new PartyConfiguration(party.members(), party.selected(), party.levels(),
                    party.weapons().with(character, replacement), party.artifacts()));
        }
        return replacement;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPickupExperience(PlayerXpEvent.PickupXp event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Session session = session(player);
        PartyConfiguration party = session == null ? load(player) : session.party;
        if (party.members().isEmpty()) {
            return;
        }
        int members = party.members().size();
        int perMember = (int) ((event.getOrb().getValue() + (long) members - 1) / members);
        var levels = party.levels();
        for (PartyCharacter character : party.members()) {
            levels = levels.with(character, levels.progress(character).gain(perMember));
        }
        updateLevels(player, session, party, levels);
    }

    private static void updateLevels(ServerPlayer player, Session session, PartyConfiguration party,
                                     CharacterLevels levels) {
        if (levels == party.levels()) {
            return;
        }
        var next = new PartyConfiguration(party.members(), party.selected(), levels, party.weapons(), party.artifacts());
        if (session == null) {
            save(player, next);
            if (hasCharacterHealth(player) && levels.level(PartyCharacter.TRAVELER_LIGHT) != party.levels().level(PartyCharacter.TRAVELER_LIGHT)) {
                applyTravelerHealth(player, next);
            }
        } else {
            update(player, session, next);
        }
    }

    private static Session session(ServerPlayer player) {
        return player == null ? null : SESSIONS.get(player.getUUID());
    }

    private static boolean update(ServerPlayer player, Session session, PartyConfiguration next) {
        return update(player,session,next,false);
    }

    private static boolean update(ServerPlayer player, Session session, PartyConfiguration next, boolean fallen) {
        PartyConfiguration before = session.party;
        if (!fallen && PartyDeath.down(player)) return false;
        if (next.selected()!=before.selected() && !PartyHealth.alive(player,next.selected())) {
            next=PartyHealth.firstAlive(player,next);
            if (next==null) return false;
        }
        if (before == next) {
            return false;
        }
        session.party = next;
        save(player, next);
        PartyHealth.apply(player,next,next.selected(),fallen);
        PartyNetwork.sendParty(player, next);
        if (before.selected() != next.selected()) {
            ServerActionMotion.cancelAttack(player);
            PartyNetwork.broadcastAppearance(player, next.selected());
        }
        return true;
    }

    static boolean takeOver(ServerPlayer player) {
        var session=session(player);
        if (session==null) return false;
        var next=PartyHealth.firstAlive(player,session.party);
        if (next==null) return false;
        PartyDeath.clear(player);
        session.switchReadyAt=player.level().getGameTime()*50+PartyConfiguration.SWITCH_COOLDOWN_MS;
        update(player,session,next,true);
        spawnSwitchParticles(player,next.selected());
        return true;
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Session session=session(player);
        if (!event.isEndConquered() && PartyHealth.wiped(player)) {
            PartyHealth.respawn(player,session==null ? load(player) : session.party,session!=null);
        }
        if (session!=null) {
            session.switchReadyAt=0;
            PartyNetwork.sendParty(player,session.party);
            PartyNetwork.broadcastAppearance(player,session.party.selected());
            giaction.element.ElementCombat.sync(player);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player && session(player)==null
                && hasCharacterHealth(event.getOriginal()) && !PartyHealth.wiped(player)) {
            applyTravelerHealth(player,load(player));
            if (event.isWasDeath()) player.setHealth(player.getMaxHealth());
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isAlive() &&
                (hasCharacterHealth(player) || PartyHealth.active(player)!=PartyCharacter.TRAVELER_LIGHT)) {
            applyTravelerHealth(player,load(player));
        }
    }

    private static boolean hasCharacterHealth(Player player) {
        var attribute=player.getAttribute(Attributes.MAX_HEALTH);
        return attribute!=null && attribute.getModifier(CHARACTER_HEALTH)!=null;
    }

    private static void applyCharacterHealth(ServerPlayer player, PartyConfiguration party) {
        if (party.selected()!=null) PartyHealth.apply(player,party,party.selected(),false);
    }

    private static void applyTravelerHealth(ServerPlayer player, PartyConfiguration party) {
        PartyHealth.apply(player,party,PartyCharacter.TRAVELER_LIGHT,false);
    }

    static void installHealth(ServerPlayer player,PartyConfiguration party,PartyCharacter character,float hp,boolean revive) {
        var attribute=player.getAttribute(Attributes.MAX_HEALTH);
        if (attribute==null || !player.isAlive()) return;
        var previous=attribute.getModifier(CHARACTER_HEALTH);
        double adjustment=party.levels().owns(character)
                ? HealthUnits.CHARACTER.vanilla(party.stats(character).total(ArtifactStat.HP))-attribute.getBaseValue() : 0;
        boolean changed=previous==null || previous.getAmount()!=adjustment;
        if (!changed && !revive && player.getHealth()==hp) return;
        if (changed) {
            attribute.removeModifier(CHARACTER_HEALTH);
            attribute.addPermanentModifier(new AttributeModifier(CHARACTER_HEALTH,"GI Action character health",
                    adjustment,AttributeModifier.Operation.ADDITION));
        }
        player.setHealth(revive ? .4f*player.getMaxHealth() : Math.min(hp,player.getMaxHealth()));
        if (player.connection!=null) {
            player.connection.send(new ClientboundUpdateAttributesPacket(player.getId(),List.of(attribute)));
            PartyNetwork.sendCharacterVitals(player);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof ServerPlayer player) {
            Session session = session(player);
            PartyNetwork.sendAppearance(observer, player, session == null ? null : session.party.selected());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PartyDeath.disconnect(player);
            setMode(player, false);
        }
    }

    private static PartyConfiguration load(ServerPlayer player) {
        CompoundTag data = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(DATA_KEY);
        CharacterLevels levels = CharacterLevels.load(data.getCompound("CharacterLevels"));
        var weapons = new CharacterWeapons(data.getCompound("Weapons"));
        var artifacts = new CharacterArtifacts(data.getCompound("Artifacts"));
        List<PartyCharacter> members = new ArrayList<>(PartyConfiguration.CAPACITY);
        ListTag stored = data.getList("Members", Tag.TAG_STRING);
        for (int i = 0; i < stored.size() && members.size() < PartyConfiguration.CAPACITY; i++) {
            PartyCharacter character = PartyCharacter.fromId(stored.getString(i));
            if (character != null && levels.owns(character) && !members.contains(character)) {
                members.add(character);
            }
        }
        if (members.isEmpty()) {
            PartyCharacter first = levels.firstOwned();
            return first == null ? new PartyConfiguration(List.of(), null, levels, weapons, artifacts)
                    : new PartyConfiguration(List.of(first), first, levels, weapons, artifacts);
        }
        PartyCharacter selected = PartyCharacter.fromId(data.getString("Selected"));
        return new PartyConfiguration(members, members.contains(selected) ? selected : members.get(0), levels, weapons, artifacts);
    }

    private static void save(ServerPlayer player, PartyConfiguration party) {
        CompoundTag forgeData = player.getPersistentData();
        CompoundTag persisted = forgeData.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag data = new CompoundTag();
        ListTag members = new ListTag();
        for (PartyCharacter character : party.members()) {
            members.add(StringTag.valueOf(character.id()));
        }
        data.put("Members", members);
        if (party.selected() != null) {
            data.putString("Selected", party.selected().id());
        }
        data.put("CharacterLevels", party.levels().save());
        data.put("Weapons", party.weapons().save());
        data.put("Artifacts", party.artifacts().save());
        persisted.put(DATA_KEY, data);
        forgeData.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static void spawnSwitchParticles(ServerPlayer player, PartyCharacter character) {
        int color = character.color();
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(
                (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F), 0.9F);
        var level = player.serverLevel();
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            double radius = 0.46 + 0.015 * i;
            level.sendParticles(dust, player.getX() + Math.cos(angle) * radius, player.getY() + 0.2 + 0.11 * i,
                    player.getZ() + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.9, player.getZ(),
                6, 0.37, 0.45, 0.37, 0.024);
    }

    private static final class Session {
        private PartyConfiguration party;
        private long switchReadyAt;

        private Session(PartyConfiguration party) {
            this.party = party;
        }
    }
}
