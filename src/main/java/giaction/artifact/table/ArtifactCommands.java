package giaction.artifact.table;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import giaction.GIAction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.ToIntFunction;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class ArtifactCommands {
    private static final SimpleCommandExceptionType ABOVE_LIMIT = new SimpleCommandExceptionType(
            Component.translatable("commands.giaction.artifacts.limit", ArtifactBalance.MAX_BALANCE));

    private ArtifactCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("artifacts")
                .requires(source -> source.hasPermission(2))
                .then(currency("exp", Currency.EXPERIENCE))
                .then(currency("fund", Currency.FUNDS)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> currency(String name, Currency currency) {
        return Commands.literal(name)
                .then(Commands.literal("get")
                        .executes(ctx -> show(ctx.getSource(), ctx.getSource().getPlayerOrException(), currency))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> show(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), currency))))
                .then(change("set", currency, false))
                .then(change("add", currency, true));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> change(String operation, Currency currency, boolean add) {
        var number = add ? IntegerArgumentType.integer() : IntegerArgumentType.integer(0, ArtifactBalance.MAX_BALANCE);
        return Commands.literal(operation)
                .then(Commands.argument("amount", number)
                        .executes(ctx -> changeBalance(ctx, ctx.getSource().getPlayerOrException(), currency, add))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> changeBalance(ctx, EntityArgument.getPlayer(ctx, "player"), currency, add))));
    }

    private static int changeBalance(CommandContext<CommandSourceStack> ctx, ServerPlayer player, Currency currency,
                                     boolean add) throws CommandSyntaxException {
        ArtifactBalance balance = ArtifactBalance.forPlayer(player);
        ArtifactBalance.Amount current = balance.get(player);
        int requested = IntegerArgumentType.getInteger(ctx, "amount");
        long updated = add ? (long) currency.value.applyAsInt(current) + requested : requested;
        if (updated > ArtifactBalance.MAX_BALANCE) {
            throw ABOVE_LIMIT.create();
        }
        int amount = (int) Math.max(0, updated);
        balance.set(player, currency == Currency.EXPERIENCE
                ? new ArtifactBalance.Amount(amount, current.funds())
                : new ArtifactBalance.Amount(current.experience(), amount));
        return report(ctx.getSource(), player, currency, amount);
    }

    private static int show(CommandSourceStack source, ServerPlayer player, Currency currency) {
        return report(source, player, currency, currency.value.applyAsInt(ArtifactBalance.forPlayer(player).get(player)));
    }

    private static int report(CommandSourceStack source, ServerPlayer player, Currency currency, int amount) {
        source.sendSuccess(() -> Component.translatable("commands.giaction.artifacts.balance",
                player.getDisplayName(), Component.translatable(currency.label), amount), false);
        return amount;
    }

    private enum Currency {
        EXPERIENCE("commands.giaction.artifacts.exp", ArtifactBalance.Amount::experience),
        FUNDS("commands.giaction.artifacts.fund", ArtifactBalance.Amount::funds);

        private final String label;
        private final ToIntFunction<ArtifactBalance.Amount> value;

        Currency(String label, ToIntFunction<ArtifactBalance.Amount> value) {
            this.label = label;
            this.value = value;
        }
    }
}
