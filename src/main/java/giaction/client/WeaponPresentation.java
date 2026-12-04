package giaction.client;

import com.mojang.datafixers.util.Either;
import giaction.GIAction;
import giaction.item.StoryItem;
import giaction.weapon.WeaponItem;
import giaction.weapon.Weapons;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class WeaponPresentation {
    private static final int MAX_WIDTH = 360;
    private static final int SCREEN_MARGIN = 16;
    private static StoryPages currentStory;
    private static boolean renderedStory;
    private static boolean pageKeyDown;

    private WeaponPresentation() {}

    @Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                ResourceLocation property = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "ascension");
                Weapons.registered().forEach(reference -> {
                    WeaponItem weapon = reference.get();
                    ItemProperties.register(weapon, property, (stack, level, entity, seed) -> weapon.ascension(stack));
                });
            });
        }

        @SubscribeEvent
        public static void registerTooltip(RegisterClientTooltipComponentFactoriesEvent event) {
            event.register(TooltipText.class, text -> text);
        }
    }

    @SubscribeEvent
    public static void gatherTooltip(RenderTooltipEvent.GatherComponents event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof StoryItem storyItem)) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int width = Math.max(1, Math.min(MAX_WIDTH, event.getScreenWidth() - SCREEN_MARGIN));
        int height = Math.max(font.lineHeight, event.getScreenHeight() - SCREEN_MARGIN);
        Component name = stack.getHoverName().copy().withStyle(storyItem.tooltipNameColor(stack));
        List<FormattedCharSequence> lines;
        if (Screen.hasShiftDown()) {
            lines = storyLines(mc.screen, stack, font, width, height, name, storyItem.story(stack));
        } else {
            List<Component> details = new ArrayList<>();
            details.add(name);
            stack.getItem().appendHoverText(stack, mc.level, details, TooltipFlag.NORMAL);
            lines = details.stream().flatMap(line -> wrap(font, line, width).stream()).toList();
        }

        int lineHeight = font.lineHeight + 1;
        float scale = Math.min(1, height / (float) (lines.size() * lineHeight));
        event.getTooltipElements().clear();
        event.getTooltipElements().add(Either.right(new TooltipText(lines, lineHeight, scale)));
    }

    @SubscribeEvent
    public static void onPageKey(ScreenEvent.KeyPressed.Pre event) {
        if (event.getKeyCode() != GLFW.GLFW_KEY_Z || (event.getModifiers() & GLFW.GLFW_MOD_SHIFT) == 0
                || currentStory == null || currentStory.screen != event.getScreen() || currentStory.pageCount < 2) {
            return;
        }
        if (!pageKeyDown) {
            currentStory.page = (currentStory.page + 1) % currentStory.pageCount;
            pageKeyDown = true;
        }
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onKeyReleased(ScreenEvent.KeyReleased.Pre event) {
        if (event.getKeyCode() == GLFW.GLFW_KEY_Z) {
            pageKeyDown = false;
        } else if ((event.getKeyCode() == GLFW.GLFW_KEY_LEFT_SHIFT || event.getKeyCode() == GLFW.GLFW_KEY_RIGHT_SHIFT)
                && !Screen.hasShiftDown()) {
            currentStory = null;
        }
    }

    @SubscribeEvent
    public static void onPageCharacter(ScreenEvent.CharacterTyped.Pre event) {
        if (pageKeyDown && (event.getCodePoint() == 'z' || event.getCodePoint() == 'Z')) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onScreenClosing(ScreenEvent.Closing event) {
        currentStory = null;
        pageKeyDown = false;
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            renderedStory = false;
        } else if (!renderedStory) {
            currentStory = null;
        }
    }

    private static List<FormattedCharSequence> storyLines(Screen screen, ItemStack stack, Font font,
                                                         int width, int height, Component name, String story) {
        List<FormattedCharSequence> lines = new ArrayList<>(wrap(font, name, width));
        if (story.isEmpty()) {
            return lines;
        }
        if (currentStory == null || currentStory.screen != screen || currentStory.stack != stack
                || currentStory.font != font || currentStory.width != width || !currentStory.text.equals(story)) {
            currentStory = new StoryPages(screen, stack, font, width, story,
                    wrap(font, Component.literal(story).withStyle(ChatFormatting.GRAY), width));
        }
        renderedStory = true;
        int bodyRows = Math.max(1, height / (font.lineHeight + 1) - lines.size());
        boolean paginated = currentStory.lines.size() > bodyRows;
        if (paginated) {
            bodyRows = Math.max(1, bodyRows - Math.max(1, font.wordWrapHeight(
                    pageLabel(currentStory.lines.size(), currentStory.lines.size()), width) / font.lineHeight));
        }
        int pageCount = (currentStory.lines.size() + bodyRows - 1) / bodyRows;
        currentStory.pageCount = pageCount;
        currentStory.page = Math.min(currentStory.page, pageCount - 1);
        int first = currentStory.page * bodyRows;
        lines.addAll(currentStory.lines.subList(first, Math.min(first + bodyRows, currentStory.lines.size())));
        if (paginated) {
            lines.addAll(wrap(font, pageLabel(currentStory.page + 1, pageCount), width));
        }
        return lines;
    }

    private static Component pageLabel(int page, int count) {
        return Component.translatable("tooltip.giaction.weapon.story_page", page, count)
                .withStyle(ChatFormatting.GRAY);
    }

    private static List<FormattedCharSequence> wrap(Font font, Component text, int width) {
        String plain = text.getString();
        if (!plain.contains("\n") && !plain.isEmpty()) {
            return font.split(text, width);
        }
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (String line : plain.split("\n", -1)) {
            if (line.isEmpty()) {
                lines.add(FormattedCharSequence.EMPTY);
            } else {
                lines.addAll(font.split(Component.literal(line).setStyle(text.getStyle()), width));
            }
        }
        return lines;
    }

    private static final class StoryPages {
        private final Screen screen;
        private final ItemStack stack;
        private final Font font;
        private final int width;
        private final String text;
        private final List<FormattedCharSequence> lines;
        private int page;
        private int pageCount = 1;

        private StoryPages(Screen screen, ItemStack stack, Font font, int width, String text,
                           List<FormattedCharSequence> lines) {
            this.screen = screen;
            this.stack = stack;
            this.font = font;
            this.width = width;
            this.text = text;
            this.lines = lines;
        }
    }

    private record TooltipText(List<FormattedCharSequence> lines, int lineHeight, float scale)
            implements TooltipComponent, ClientTooltipComponent {
        @Override
        public int getHeight() {
            return (int) Math.ceil(lines.size() * lineHeight * scale) + 2;
        }

        @Override
        public int getWidth(Font font) {
            return (int) Math.ceil(lines.stream().mapToInt(font::width).max().orElse(0) * scale);
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            graphics.pose().scale(scale, scale, 1);
            for (int i = 0; i < lines.size(); i++) {
                graphics.drawString(font, lines.get(i), 0, i * lineHeight, 0xFFFFFFFF, true);
            }
            graphics.pose().popPose();
        }
    }
}
