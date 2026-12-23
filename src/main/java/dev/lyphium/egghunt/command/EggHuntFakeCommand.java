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

public final class EggHuntFakeCommand implements SubCommand {

    @Getter
    private final String name = "fake";

    @Getter
    private final String minimumPermission = PermissionConstants.SPAWN;

    @Getter
    private final Component description = Component.translatable("egghunt.command.egghunt.fake.description");

    private final EggManager eggManager;

    public EggHuntFakeCommand(EggManager eggManager) {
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

        final boolean success = eggManager.spawn(player.getLocation(), true, true);
        if (success) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.fake.success")));
            return 1;
        } else {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.fake.failure")));
            return 0;
        }
    }

    private int handleOther(CommandContext<CommandSourceStack> ctx) {
        final List<Player> targets;
        try {
            targets = ctx.getArgument("player", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        } catch (CommandSyntaxException e) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.fake.unknown_user")));
            return 0;
        }

        if (targets.isEmpty()) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.fake.unknown_user")));
            return 0;
        }

        boolean success = true;
        for (final Player target : targets) {
            success &= eggManager.spawn(target.getLocation(), true, true);
        }

        if (success) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.fake.success")));
            return targets.size();
        } else {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.fake.failure")));
            return 0;
        }
    }
}
