package giaction.client;

import com.mojang.blaze3d.platform.InputConstants;
import giaction.GIAction;
import giaction.interaction.InteractionNetwork;
import giaction.movement.MotionNetwork;
import giaction.movement.ActionMotion;
import giaction.attack.sword_common_1.SwordStage;
import giaction.party.PartyCharacter;
import giaction.party.PartyConfiguration;
import giaction.party.PartyNetwork;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class ActionMode {
    private static final double DEFAULT_DISTANCE = 4;
    private static final double MIN_DISTANCE = 2;
    private static final double MAX_DISTANCE = 8;
    private static final long ZOOM_MS = 220;
    private static final long TRANSITION_MS = 3000;
    private static final long FADE_MS = 300;
    private static final long CHARGED_HOLD_MS = 170;
    private static long attackPressed = -1;
    private static final long PARTY_HOLD_MS = 1500;
    private static final Component PAUSE_MENU_TITLE = Component.translatable("menu.game");

    private static CameraType previousCamera;
    private static Entity stepPlayer;
    private static int stepTick;
    private static boolean wasDown;
    private static double stepRise;
    private static EntryScreen transition;
    private static ActionParty party;
    private static ActionHud hud;
    private static boolean mappingsInstalled;
    private static boolean hotbarVisible;
    private static boolean cursorReleased;
    private static boolean restoreVisibleGui;
    private static double zoomFrom = DEFAULT_DISTANCE;
    private static double zoomTarget = DEFAULT_DISTANCE;
    private static long zoomStarted;
    private static long partyHoldStarted = -1;
    private static boolean partyHoldTriggered;
    private static final ActionInteractionList INTERACTIONS = new ActionInteractionList();
    private static LocalPlayer interactionPlayer;
    private static ClientLevel interactionLevel;
    private static int nextInteractionScan;

    private ActionMode() {}

    static boolean isActive() {
        return party != null;
    }

    static boolean canDash() {
        return isActive() && !hotbarVisible && !cursorReleased;
    }

    static boolean hasHiddenHotbar() {
        return isActive() && !hotbarVisible;
    }

    static boolean showsInteractions(Minecraft mc) {
        return hasHiddenHotbar() && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && !mc.player.isSleeping() && mc.screen == null && mc.getOverlay() == null;
    }

    static ActionInteractionList interactions() {
        return INTERACTIONS;
    }

    public static void receiveInteractionResult(int requestId, boolean completed) {
        INTERACTIONS.receiveUse(requestId, completed);
    }

    static void energy(net.minecraft.nbt.CompoundTag state) {
        if (party != null) party.energy(state);
    }

    static void updateParty(PartyConfiguration configuration,float[] ratios) {
        if (party != null) {
            var before = party.configuration().selected();
            party.update(configuration,ratios,ActionParty.clock());
            var player = Minecraft.getInstance().player;
            if (player != null && before != configuration.selected()) {
                attackPressed = -1;
                resetHealthBar(player);
            }
        }
    }

    static void resetHealthBar(LocalPlayer player) {
        if (hud != null) {
            hud.resetHealth(player, Util.getMillis());
        }
    }

    @Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            ActionKeys.register(event);
        }

        @SubscribeEvent
        public static void registerHud(RegisterGuiOverlaysEvent event) {
            event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "action_hud",
                    (gui, graphics, partialTick, width, height) -> {
                        Minecraft mc = Minecraft.getInstance();
                        if (isActive() && mc.player != null && !mc.options.hideGui) {
                            hud.render(mc, graphics, party, hotbarVisible, cursorReleased, width, height);
                            if (showsInteractions(mc)) {
                                ActionInteractionHud.render(graphics, mc, INTERACTIONS, width, height);
                            }
                            if (mc.screen == null && partyHoldStarted >= 0) {
                                float progress = Mth.clamp((Util.getMillis() - partyHoldStarted)
                                        / (float) PARTY_HOLD_MS, 0, 1);
                                ActionHud.drawPartyHold(mc, graphics, width, progress);
                            }
                        }
                    });
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.START) {
            if (hud != null && mc.player != null) {
                long now = Util.getMillis();
                hud.updateHealth(mc.player, now);
                var p = mc.player;
                double rise = p.getY() - p.yo;
                if (isActive() && p.onGround() && rise > 0.6 && rise <= 1.001 && !p.isPassenger()) {
                    stepPlayer = p;
                    stepTick = p.tickCount;
                    stepRise = rise;
                } else if (p != stepPlayer || p.tickCount - stepTick >= 2 || !isActive()) {
                    stepPlayer = null;
                }
                party.updateBurstAvailability(ActionParty.clock());
            }
            return;
        }
        if (!mappingsInstalled) {
            installKeyContexts(mc);
            mappingsInstalled = true;
        }
        if (mc.player == null || mc.level == null) {
            stop(mc);
            return;
        }
        if (giaction.party.PartyDeath.down(mc.player)) {
            if (!wasDown && mc.screen!=null && !isPauseMenu(mc.screen)
                    && !(mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen)) mc.setScreen(null);
            wasDown=true;
            attackPressed=-1;
            cancelPartyHold(mc);
            if (mc.screen==null) {
                if (cursorReleased) mc.mouseHandler.grabMouse();
                cursorReleased=false;
                net.minecraft.client.KeyMapping.releaseAll();
                for (var key:ActionKeys.configurable()) {
                    key.setDown(false);
                    while (key.consumeClick()) {}
                }
            }
            return;
        }
        wasDown=false;
        if (transition != null && mc.screen != transition) {
            transition = null;
        }
        if (mc.screen != null || mc.getOverlay() != null) {
            attackPressed = -1;
            cursorReleased = false;
            cancelPartyHold(mc);
            return;
        }
        if (ActionKeys.TOGGLE.consumeClick()) {
            if (isActive()) {
                PartyNetwork.setMode(false);
                stop(mc);
            } else {
                transition = new EntryScreen();
                mc.setScreen(transition);
                if (mc.screen == transition) {
                    ActionSounds.TELEPORT.play();
                }
            }
            return;
        }
        if (!isActive()) {
            return;
        }
        setCamera(mc, CameraType.THIRD_PERSON_BACK);
        updateCursor(mc);
        if (updatePartyHold(mc)) {
            return;
        }
        for (ActionKeys.Action action : ActionKeys.Action.values()) {
            if (action.key != null && action.key.consumeClick()) {
                activate(mc, action);
                if (mc.screen != null) {
                    break;
                }
            }
        }
        if (attackPressed >= 0) {
            if (!canAttack(mc)) {
                attackPressed = -1;
            } else if (Util.getMillis() - attackPressed >= CHARGED_HOLD_MS) {
                MotionNetwork.attack(SwordStage.Input.HOLD);
                attackPressed = -1;
            }
        }
        updateInteractions(mc);
        if (deathLocked() || handControlsBlocked()) {
            clearHandInputs(mc);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreenOpening(ScreenEvent.Opening event) {
        if (isActive() && event.getNewScreen() != event.getCurrentScreen() && isPauseMenu(event.getNewScreen())) {
            ActionSounds.ESC_MENU_OPEN.play();
        }
    }

    @SubscribeEvent
    public static void onScreenClosing(ScreenEvent.Closing event) {
        if (isActive() && isPauseMenu(event.getScreen())) {
            ActionSounds.ESC_MENU_CLOSE.play();
        }
    }

    private static boolean isPauseMenu(Screen screen) {
        return screen instanceof PauseScreen && PAUSE_MENU_TITLE.equals(screen.getTitle());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        stop(Minecraft.getInstance());
        ClientPartyState.clear();
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START && transition != null && mc.screen == transition
                && transition.opacity(Util.getMillis()) == 1) {
            // Vanilla renders toasts after the current screen.
            restoreVisibleGui = !mc.options.hideGui;
            mc.options.hideGui = true;
        } else if (event.phase == TickEvent.Phase.END && restoreVisibleGui) {
            mc.options.hideGui = false;
            restoreVisibleGui = false;
        }
    }

    public static boolean deathLocked() {
        var mc=Minecraft.getInstance();
        return mc.screen==null && giaction.party.PartyDeath.down(mc.player);
    }

    private static boolean canAttack(Minecraft mc) {
        return showsInteractions(mc) && !TravelerEffects.locked(mc.player) && !ElementEffects.frozen(mc.player) && !cursorReleased && mc.isWindowActive()
                && party.configuration().selected() != null
                && !conflictsWithAction(mc.options.keyAttack);
    }

    private static void attackInput(Minecraft mc, int action) {
        if (!canAttack(mc)) {
            attackPressed = -1;
        } else if (action == GLFW.GLFW_PRESS) {
            if (mc.player.onGround()) {
                attackPressed = Util.getMillis();
            } else if (!mc.player.getAbilities().flying && !mc.player.isFallFlying()
                    && ActionMotion.clearsGround(mc.player, 2)) {
                MotionNetwork.attack(SwordStage.Input.AIR);
            }
        } else if (action == GLFW.GLFW_RELEASE && attackPressed >= 0) {
            MotionNetwork.attack(Util.getMillis() - attackPressed >= CHARGED_HOLD_MS
                    ? SwordStage.Input.HOLD : SwordStage.Input.TAP);
            attackPressed = -1;
        }
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (isActive() && mc.screen == null && mc.getOverlay() == null) {
            updateCursor(mc);
            if (mc.options.keyAttack.matches(event.getKey(), event.getScanCode())) {
                attackInput(mc, event.getAction());
            }
            if (!keyHeld(mc, ActionKeys.PARTY_SETUP)) {
                partyHoldStarted = -1;
                partyHoldTriggered = false;
            }
        }
    }

    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (deathLocked()) { event.setCanceled(true); return; }
        Minecraft mc = Minecraft.getInstance();
        if (!isActive() || mc.screen != null || mc.getOverlay() != null) {
            return;
        }
        boolean wasReleased = cursorReleased;
        updateCursor(mc);
        if (cursorReleased || wasReleased) {
            event.setCanceled(true);
            if (cursorReleased && event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT
                    && event.getAction() == GLFW.GLFW_PRESS && !mc.options.hideGui
                    && !ActionKeys.CURSOR.matchesMouse(event.getButton())) {
                ActionKeys.Action action = ActionHud.actionAtCursor(mc, party);
                if (action != null) {
                    activate(mc, action);
                }
            }
        } else if (canAttack(mc) && mc.options.keyAttack.matchesMouse(event.getButton())) {
            attackInput(mc, event.getAction());
            event.setCanceled(true);
        } else if (canDash() && event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                && event.getAction() == GLFW.GLFW_PRESS
                && !ActionKeys.INTERACT.isActiveAndMatches(InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) {
            ClientActionMotion.requestDash(mc);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (deathLocked()) { event.setCanceled(true); return; }
        if (isActive() && !hotbarVisible) {
            if (showsInteractions(Minecraft.getInstance()) && INTERACTIONS.scroll(event.getScrollDelta())) {
                event.setCanceled(true);
                return;
            }
            double nextTarget = Mth.clamp(zoomTarget - event.getScrollDelta() * 0.5, MIN_DISTANCE, MAX_DISTANCE);
            if (nextTarget != zoomTarget) {
                long now = Util.getMillis();
                zoomFrom = cameraDistance(now);
                zoomTarget = nextTarget;
                zoomStarted = now;
            }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onHandInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (deathLocked() || handControlsBlocked()) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        Camera camera = event.getCamera();
        if (isActive() && camera.isDetached() && camera.getEntity() == Minecraft.getInstance().player) {
            Entity player = camera.getEntity();
            float frame = (float) event.getPartialTick();
            Vec3 eye = player.getPosition(frame).add(0, Mth.lerp(frame, camera.eyeHeightOld, camera.eyeHeight), 0);
            if (player == stepPlayer) {
                double ticks = Mth.clamp(player.tickCount - stepTick + frame, 0, 2);
                double smooth = 0.5 - 0.5 * Math.cos(Math.PI * ticks / 2);
                eye = eye.add(0, (smooth - Math.min(1, ticks)) * stepRise, 0);
            }
            camera.setPosition(eye);
            camera.move(-camera.getMaxZoom(cameraDistance(Util.getMillis())), 0, 0);
        }
    }

    private static double cameraDistance(long now) {
        return Mth.lerp(ease((now - zoomStarted) / (double) ZOOM_MS), zoomFrom, zoomTarget);
    }

    private static double ease(double progress) {
        double clamped = Mth.clamp(progress, 0, 1);
        return clamped * clamped * (3 - 2 * clamped);
    }

    @SubscribeEvent
    public static void onVanillaHud(RenderGuiOverlayEvent.Pre event) {
        if (!isActive() || !"minecraft".equals(event.getOverlay().id().getNamespace())) {
            return;
        }
        boolean hide = switch (event.getOverlay().id().getPath()) {
            case "hotbar", "item_name" -> !hotbarVisible;
            case "crosshair", "player_health", "armor_level", "food_level", "air_level",
                    "mount_health", "jump_bar", "experience_bar", "potion_icons" -> true;
            default -> false;
        };
        if (hide) {
            event.setCanceled(true);
        }
    }

    private static void activate(Minecraft mc, ActionKeys.Action action) {
        long now = ActionParty.clock();
        switch (action) {
            case MENU -> {
                cursorReleased = false;
                mc.pauseGame(false);
            }
            case CHAT -> {
                cursorReleased = false;
                mc.setScreen(new ChatScreen(""));
            }
            case HOTBAR -> {
                hotbarVisible = !hotbarVisible;
                InteractionNetwork.hotbar(hotbarVisible);
                INTERACTIONS.clear();
                nextInteractionScan = 0;
            }
            case SKILL -> party.useSkill(now);
            case BURST -> party.useBurst(now);
            case CHARACTER -> {
                cursorReleased = false;
                ActionFullScreen.open(mc, new ActionCharacterScreen(party));
            }
            case INVENTORY -> {
                if (mc.gameMode == null) {
                    return;
                }
                if (mc.gameMode.isServerControlledInventory()) {
                    mc.player.sendOpenInventory();
                } else {
                    cursorReleased = false;
                    mc.getTutorial().onOpenInventory();
                    mc.setScreen(new InventoryScreen(mc.player));
                }
            }
            case PARTY_1, PARTY_2, PARTY_3, PARTY_4 -> {
                int slot = action.ordinal() - ActionKeys.Action.PARTY_1.ordinal();
                party.select(slot, now);
            }
            case QUESTS, WISH, JOURNAL, EVENTS, WONDERLANDS -> { }
        }
    }

    private static void enter(Minecraft mc, long now) {
        previousCamera = mc.options.getCameraType();
        party = new ActionParty();
        hud = new ActionHud();
        hud.updateHealth(mc.player, now);
        hotbarVisible = false;
        zoomFrom = DEFAULT_DISTANCE;
        zoomTarget = DEFAULT_DISTANCE;
        setCamera(mc, CameraType.THIRD_PERSON_BACK);
        PartyNetwork.setMode(true);
    }

    private static void stop(Minecraft mc) {
        attackPressed = -1;
        ClientActionMotion.reset();
        INTERACTIONS.clear();
        interactionPlayer = null;
        interactionLevel = null;
        transition = null;
        if (previousCamera != null) {
            setCamera(mc, previousCamera);
            previousCamera = null;
        }
        party = null;
        hud = null;
        partyHoldStarted = -1;
        partyHoldTriggered = false;
        if (cursorReleased && mc.screen == null && mc.player != null) {
            mc.mouseHandler.grabMouse();
        }
        cursorReleased = false;
    }

    private static void updateInteractions(Minecraft mc) {
        if (interactionPlayer != mc.player || interactionLevel != mc.level) {
            interactionPlayer = mc.player;
            interactionLevel = mc.level;
            INTERACTIONS.clear();
            nextInteractionScan = 0;
            InteractionNetwork.hotbar(hotbarVisible);
        }
        boolean pressed = ActionKeys.INTERACT.consumeClick();
        while (ActionKeys.INTERACT.consumeClick()) {
            pressed = true;
        }
        if (!showsInteractions(mc)) {
            return;
        }
        if (pressed || mc.player.tickCount >= nextInteractionScan) {
            INTERACTIONS.scan(mc.player);
            nextInteractionScan = mc.player.tickCount + 3;
        }
        if (pressed) {
            INTERACTIONS.use();
        }
    }

    private static void setCamera(Minecraft mc, CameraType camera) {
        CameraType current = mc.options.getCameraType();
        if (current == camera) {
            return;
        }
        mc.options.setCameraType(camera);
        if (current.isFirstPerson() != camera.isFirstPerson()) {
            mc.gameRenderer.checkEntityPostEffect(camera.isFirstPerson() ? mc.getCameraEntity() : null);
        }
        mc.levelRenderer.needsUpdate();
    }

    private static void updateCursor(Minecraft mc) {
        boolean held = keyHeld(mc, ActionKeys.CURSOR);
        if (held && !cursorReleased && mc.mouseHandler.isMouseGrabbed()) {
            clearHandInputs(mc);
            cursorReleased = true;
            mc.mouseHandler.releaseMouse();
        } else if (!held && cursorReleased && mc.isWindowActive()) {
            cursorReleased = false;
            mc.mouseHandler.grabMouse();
        }
    }

    private static boolean updatePartyHold(Minecraft mc) {
        if (!keyHeld(mc, ActionKeys.PARTY_SETUP)) {
            partyHoldStarted = -1;
            partyHoldTriggered = false;
            return false;
        }
        if (partyHoldTriggered || !mc.player.isAlive()) {
            return false;
        }
        long now = Util.getMillis();
        if (partyHoldStarted < 0) {
            partyHoldStarted = now;
        }
        if (now - partyHoldStarted < PARTY_HOLD_MS) {
            return false;
        }
        partyHoldTriggered = true;
        partyHoldStarted = -1;
        cursorReleased = false;
        ActionFullScreen.open(mc, new ActionPartyScreen(party));
        return true;
    }

    private static void cancelPartyHold(Minecraft mc) {
        partyHoldStarted = -1;
        partyHoldTriggered = keyHeld(mc, ActionKeys.PARTY_SETUP);
    }

    private static boolean keyHeld(Minecraft mc, KeyMapping key) {
        InputConstants.Key input = key.getKey();
        long window = mc.getWindow().getWindow();
        return !key.isUnbound() && mc.isWindowActive() && key.getKeyModifier().isActive(key.getKeyConflictContext())
                && switch (input.getType()) {
                    case KEYSYM -> InputConstants.isKeyDown(window, input.getValue());
                    case MOUSE -> GLFW.glfwGetMouseButton(window, input.getValue()) == GLFW.GLFW_PRESS;
                    case SCANCODE -> key.isDown();
                };
    }

    private static boolean handControlsBlocked() {
        return isActive() && (!hotbarVisible || cursorReleased);
    }

    private static boolean isHandControl(Minecraft mc, KeyMapping key) {
        return key == mc.options.keyAttack || key == mc.options.keyUse || key == mc.options.keyPickItem
                || key == mc.options.keyDrop || key == mc.options.keySwapOffhand;
    }

    private static void clearHandInputs(Minecraft mc) {
        for (KeyMapping key : mc.options.keyMappings) {
            if (isHandControl(mc, key)) {
                key.setDown(false);
                while (key.consumeClick()) {
                    // Clear input already queued before the hotbar or cursor changed.
                }
            }
        }
    }

    private static void installKeyContexts(Minecraft mc) {
        KeyMapping advancements = mc.options.keyAdvancements;
        boolean hasDefaultAdvancementsKey = advancements.isDefault();
        advancements.defaultKey = InputConstants.UNKNOWN;
        if (hasDefaultAdvancementsKey) {
            advancements.setKey(InputConstants.UNKNOWN);
            KeyMapping.resetMapping();
            mc.options.save();
        }
        for (KeyMapping key : mc.options.keyMappings) {
            if (key == ActionKeys.TOGGLE || key == ActionKeys.CURSOR || key == ActionKeys.PARTY_SETUP
                    || key == ActionKeys.INTERACT
                    || Arrays.stream(ActionKeys.Action.values()).anyMatch(action -> key == action.key)) {
                continue;
            }
            boolean reserved = key == mc.options.keyTogglePerspective
                    || Arrays.asList(mc.options.keyHotbarSlots).contains(key);
            key.setKeyConflictContext(new GameplayKeyContext(key, key.getKeyConflictContext(), reserved,
                    isHandControl(mc, key)));
        }
    }

    private static boolean conflictsWithAction(KeyMapping key) {
        if (ActionKeys.CURSOR.isActiveAndMatches(key.getKey())
                || ActionKeys.TOGGLE.isActiveAndMatches(key.getKey())
                || ActionKeys.PARTY_SETUP.isActiveAndMatches(key.getKey())
                || ActionKeys.INTERACT.isActiveAndMatches(key.getKey())) {
            return true;
        }
        for (ActionKeys.Action action : ActionKeys.Action.values()) {
            if (action.key != null && action.key.isActiveAndMatches(key.getKey())) {
                return true;
            }
        }
        return false;
    }

    private record GameplayKeyContext(KeyMapping mapping, IKeyConflictContext parent, boolean reserved,
                                      boolean handControl)
            implements IKeyConflictContext {
        @Override
        public boolean isActive() {
            return parent.isActive() && (!ActionKeys.MODE.isActive()
                    || !reserved && !(handControl && handControlsBlocked()) && !conflictsWithAction(mapping));
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            if (other == ActionKeys.MODE) {
                return other.conflicts(parent);
            }
            return parent.conflicts(other instanceof GameplayKeyContext wrapped ? wrapped.parent : other);
        }
    }

    private static final class EntryScreen extends Screen {
        private final long startsAt = Util.getMillis();
        private long closingAt = -1;
        private double closingOpacity;

        EntryScreen() {
            super(Component.translatable("gui.giaction.entering"));
        }

        @Override
        public void tick() {
            if (minecraft != null && minecraft.player != null && this == transition) {
                long now = Util.getMillis();
                if (closingAt < 0 && !isActive() && now - startsAt >= TRANSITION_MS - FADE_MS) {
                    enter(minecraft, now);
                }
                if (closingAt >= 0 ? now - closingAt >= FADE_MS : now - startsAt >= TRANSITION_MS) {
                    transition = null;
                    minecraft.setScreen(null);
                }
            }
        }

        @Override
        public void onClose() {
            if (closingAt < 0) {
                long now = Util.getMillis();
                closingOpacity = opacity(now);
                closingAt = now;
            }
        }

        private double opacity(long now) {
            if (closingAt >= 0) {
                return closingOpacity * (1 - ease((now - closingAt) / (double) FADE_MS));
            }
            long elapsed = now - startsAt;
            if (!isActive() && elapsed >= TRANSITION_MS - FADE_MS) {
                return 1;
            }
            return ease(Math.min(elapsed, TRANSITION_MS - elapsed) / (double) FADE_MS);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int alpha = (int) Math.round(opacity(Util.getMillis()) * 255);
            graphics.fill(0, 0, width, height, alpha << 24 | 0xFFFFFF);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
