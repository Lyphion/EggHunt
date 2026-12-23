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
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.translation.Argument;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class EggHuntToggleCommand implements SubCommand {

    @Getter
    private final String name = "toggle";

    @Getter
    private final String minimumPermission = PermissionConstants.TOGGLE;

    @Getter
    private final Component description = Component.translatable("egghunt.command.egghunt.toggle.description");

    private final EggManager eggManager;

    public EggHuntToggleCommand(EggManager eggManager) {
        this.eggManager = eggManager;
    }

    public LiteralCommandNode<CommandSourceStack> construct() {
        return Commands.literal(name)
                .requires(s -> s.getSender().hasPermission(minimumPermission))
                .executes(this::handleGlobal)
                .then(Commands.argument("player", ArgumentTypes.players())
                        .executes(this::handlePlayer))
                .build();
    }

    private int handleGlobal(CommandContext<CommandSourceStack> ctx) {
        eggManager.setActive(!eggManager.isActive());

        if (eggManager.isActive()) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.toggle.enabled")));
        } else {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.toggle.disabled")));
        }

        return 1;
    }

    private int handlePlayer(CommandContext<CommandSourceStack> ctx) {
        final List<Player> targets;
        try {
            targets = ctx.getArgument("player", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        } catch (CommandSyntaxException e) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.toggle.unknown_user")));
            return 0;
        }

        if (targets.isEmpty()) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.toggle.unknown_user")));
            return 0;
        }

        final List<Component> added = new ArrayList<>();
        final List<Component> removed = new ArrayList<>();

        for (final Player target : targets) {
            if (eggManager.getBlacklist().contains(target.getUniqueId())) {
                eggManager.getBlacklist().remove(target.getUniqueId());
                removed.add(target.displayName());
            } else {
                eggManager.getBlacklist().add(target.getUniqueId());
                added.add(target.displayName());
            }
        }

        if (!removed.isEmpty()) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.toggle.removed",
                    Argument.component("name", Component.join(JoinConfiguration.commas(true), removed)))));
        }

        if (!added.isEmpty()) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.toggle.added",
                    Argument.component("name", Component.join(JoinConfiguration.commas(true), added)))));
        }

        return targets.size();
    }
}
