package giaction.world;

import giaction.world.TargetRules.Group;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import giaction.GIAction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashSet;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class WorldSettingsCommands {
    private WorldSettingsCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var dispatcher = event.getDispatcher();
        for (Group group : Group.values()) {
            var cmd = Commands.literal("gi_" + group.key.toLowerCase(java.util.Locale.ROOT));
            cmd.then(Commands.literal("get").executes(ctx -> {
                var lines = WorldLevel.get(ctx.getSource().getServer()).rules(group).lines();
                ctx.getSource().sendSuccess(() -> Component.literal(lines.toString()), false);
                return lines.size();
            }));
            for (boolean add : new boolean[]{false, true}) {
                cmd.then(Commands.literal(add ? "add" : "remove").requires(WorldSettingsCommands::mayEdit)
                        .then(Commands.argument("rule", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    var source = ctx.getSource();
                                    var settings = WorldLevel.get(source.getServer());
                                    var lines = new LinkedHashSet<>(settings.rules(group).lines());
                                    String line = ctx.getArgument("rule", String.class).strip();
                                    boolean changed = add ? lines.add(line) : lines.remove(line);
                                    if (!changed || !settings.setRules(group, java.util.List.copyOf(lines))) {
                                        source.sendFailure(Component.translatable("gui.giaction.settings.list.rule_invalid"));
                                        return 0;
                                    }
                                    WorldLevelNetwork.broadcast(source.getServer());
                                    source.sendSuccess(() -> Component.literal(lines.toString()), true);
                                    return 1;
                                })));
            }
            dispatcher.register(cmd);
        }
        dispatcher.register(Commands.literal("world_level")
                .then(Commands.literal("get").executes(ctx -> showLevel(ctx.getSource(), null)))
                .then(Commands.literal("set").requires(WorldSettingsCommands::mayEdit)
                        .then(Commands.argument("level", IntegerArgumentType.integer(WorldLevel.MIN, WorldLevel.MAX))
                                .executes(ctx -> showLevel(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"))))));
        dispatcher.register(Commands.literal("gi_unclimbable")
                .then(Commands.literal("get")
                        .then(Commands.argument("block", BlockStateArgument.block(event.getBuildContext()))
                                .executes(ctx -> showBlock(ctx.getSource(), BuiltInRegistries.BLOCK.getKey(
                                        BlockStateArgument.getBlock(ctx, "block").getState().getBlock()), null))))
                .then(Commands.literal("set").requires(WorldSettingsCommands::mayEdit)
                        .then(Commands.argument("block", BlockStateArgument.block(event.getBuildContext()))
                                .then(Commands.argument("unclimbable", BoolArgumentType.bool())
                                        .executes(ctx -> showBlock(ctx.getSource(), BuiltInRegistries.BLOCK.getKey(
                                                BlockStateArgument.getBlock(ctx, "block").getState().getBlock()),
                                                BoolArgumentType.getBool(ctx, "unclimbable")))))));
    }

    private static boolean mayEdit(CommandSourceStack source) {
        return source.hasPermission(2) || source.getPlayer() != null && WorldLevelNetwork.mayEdit(source.getPlayer());
    }

    private static int showLevel(CommandSourceStack source, Integer level) {
        WorldLevel settings = WorldLevel.get(source.getServer());
        if (level != null && settings.set(level)) {
            WorldLevelNetwork.broadcast(source.getServer());
        }
        int value = settings.value();
        source.sendSuccess(() -> Component.translatable("commands.giaction.world_level", value), level != null);
        return value;
    }

    private static int showBlock(CommandSourceStack source, ResourceLocation id, Boolean value) {
        WorldLevel settings = WorldLevel.get(source.getServer());
        if (value != null) {
            var blocks = new LinkedHashSet<>(settings.unclimbable());
            if (value) {
                blocks.add(id);
            } else {
                blocks.remove(id);
            }
            if (settings.setUnclimbable(blocks)) {
                WorldLevelNetwork.broadcast(source.getServer());
            }
        }
        boolean excluded = settings.isUnclimbable(id);
        source.sendSuccess(() -> Component.translatable("commands.giaction.unclimbable", id, excluded), value != null);
        return excluded ? 1 : 0;
    }
}
