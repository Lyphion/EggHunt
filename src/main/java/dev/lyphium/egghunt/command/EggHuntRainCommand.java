package dev.lyphium.egghunt.command;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.lyphium.egghunt.manager.EggManager;
import dev.lyphium.egghunt.util.PermissionConstants;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import lombok.Getter;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.List;

public final class EggHuntRainCommand implements SubCommand {

    @Getter
    private final String name = "rain";

    @Getter
    private final String minimumPermission = PermissionConstants.SPAWN;

    @Getter
    private final Component description = Component.translatable("egghunt.command.egghunt.rain.description");

    private final EggManager eggManager;

    public EggHuntRainCommand(EggManager eggManager) {
        this.eggManager = eggManager;
    }

    public LiteralCommandNode<CommandSourceStack> construct() {
        return Commands.literal(name)
                .requires(s -> s.getSender().hasPermission(minimumPermission))
                .executes(this::handleSelf)
                .then(Commands.argument("player", ArgumentTypes.players())
                        .executes(this::handleOther)
                )
                .build();
    }

    private int handleSelf(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        final Player player = ctx.getSource().getPlayerOrThrow();

        eggManager.rain(player.getLocation());
        ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.rain.success")));

        return 1;
    }

    private int handleOther(CommandContext<CommandSourceStack> ctx) {
        final List<Player> targets;
        try {
            targets = ctx.getArgument("player", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        } catch (CommandSyntaxException e) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.rain.unknown_user")));
            return 0;
        }

        if (targets.isEmpty()) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.rain.unknown_user")));
            return 0;
        }

        for (final Player target : targets) {
            eggManager.rain(target.getLocation());
        }

        ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.rain.success")));

        return targets.size();
    }
}
