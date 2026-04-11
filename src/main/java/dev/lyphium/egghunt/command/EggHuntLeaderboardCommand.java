package dev.lyphium.egghunt.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.lyphium.egghunt.manager.ResourceManager;
import dev.lyphium.egghunt.manager.StatisticManager;
import dev.lyphium.egghunt.util.ColorConstants;
import dev.lyphium.egghunt.util.PermissionConstants;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import lombok.Getter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

@SuppressWarnings("SameReturnValue")
public final class EggHuntLeaderboardCommand implements SubCommand {

    @Getter
    private final String name = "leaderboard";

    @Getter
    private final String minimumPermission = PermissionConstants.LEADERBOARD;

    @Getter
    private final Component description = Component.translatable("egghunt.command.egghunt.leaderboard.description");

    private final JavaPlugin plugin;

    private final ResourceManager resourceManager;
    private final StatisticManager statisticManager;

    public EggHuntLeaderboardCommand(
            JavaPlugin plugin,
            ResourceManager resourceManager,
            StatisticManager statisticManager
    ) {
        this.plugin = plugin;
        this.resourceManager = resourceManager;
        this.statisticManager = statisticManager;
    }

    public LiteralCommandNode<CommandSourceStack> construct() {
        return Commands.literal(name)
                .requires(s -> s.getSender().hasPermission(minimumPermission))
                .executes(this::handle)
                .build();
    }

    private int handle(CommandContext<CommandSourceStack> ctx) {
        final CommandSender executor = SubCommand.getExecutor(ctx);

        // Leaderboard is calculated async to relax main thread
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            // Get leaderboard
            final List<Pair<String, Integer>> leaderboard = statisticManager.getLeaderboard(resourceManager.getLeaderboardSize());

            executor.sendMessage(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.leaderboard.menu")));

            // Send top players
            int lastRank = 0;
            for (int i = 0; i < leaderboard.size(); i++) {
                final Pair<String, Integer> statistic = leaderboard.get(i);
                final int rank;
                if (i > 0 && leaderboard.get(i - 1).getRight().equals(statistic.getRight())) {
                    rank = lastRank;
                } else {
                    rank = lastRank = i + 1;
                }

                final TextComponent.Builder builder = Component.text()
                        .content("» ").color(NamedTextColor.GRAY)
                        .append(Component.text("#" + rank, ColorConstants.HIGHLIGHT))
                        .append(Component.text(": ", NamedTextColor.GRAY))
                        .append(Component.text(statistic.getLeft(), executor instanceof Player && statistic.getLeft().equals(executor.getName()) ? NamedTextColor.GREEN : NamedTextColor.WHITE))
                        .append(Component.text(" (", NamedTextColor.GRAY))
                        .append(Component.text(statistic.getRight(), NamedTextColor.RED))
                        .append(Component.text(")", NamedTextColor.GRAY));

                executor.sendMessage(builder.build());
            }

            // If player is not contained, extend the leaderboard
            if (executor instanceof Player player && leaderboard.stream().noneMatch(s -> s.getLeft().equals(executor.getName()))) {
                final Pair<Integer, Integer> statistic = statisticManager.getStatistic(player.getUniqueId());

                if (statistic.getLeft() == -1)
                    return;

                final TextComponent.Builder builder = Component.text()
                        .content("» ").color(NamedTextColor.GRAY)
                        .append(Component.text("#" + statistic.getLeft(), ColorConstants.HIGHLIGHT))
                        .append(Component.text(": ", NamedTextColor.GRAY))
                        .append(Component.text(player.getName(), NamedTextColor.GREEN))
                        .append(Component.text(" (", NamedTextColor.GRAY))
                        .append(Component.text(statistic.getRight(), NamedTextColor.RED))
                        .append(Component.text(")", NamedTextColor.GRAY));

                executor.sendMessage(builder.build());
            }
        });

        return Command.SINGLE_SUCCESS;
    }
}
