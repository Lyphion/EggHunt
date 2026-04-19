package dev.lyphium.egghunt.data;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Easter egg drop with command.
 *
 * @param id      ID of the drop.
 * @param command Possible command drop of an Easter egg.
 * @param weight  Weight of this drop, compared to others.
 */
public record CommandEasterEggDrop(UUID id, String command, int weight) implements EasterEggDrop {

    private static final Random RANDOM = new Random(System.currentTimeMillis());

    /**
     * Create a new Easter egg drop with a server command.
     *
     * @param command Command to be executed by the console
     * @param weight  Weight of this drop, compared to others
     */
    public CommandEasterEggDrop(String command, int weight) {
        this(UUID.randomUUID(), command, weight);
    }

    /**
     * Create a new Easter egg drop with a server command.
     *
     * @param id      ID of the drop
     * @param command Command to be executed by the console
     * @param weight  Weight of this drop, compared to others
     */
    public CommandEasterEggDrop(UUID id, String command, int weight) {
        this.id = id;
        this.weight = Math.max(1, weight);
        this.command = command;
    }

    /**
     * Format the command string and replace placeholders.
     *
     * @param player  Player targeting the command
     * @return Formated command.
     */
    public String formattedCommand(Player player) {
        return formatCommand(command, player);
    }

    /**
     * Format the command string and replace placeholders.
     *
     * @param command Command to format
     * @param player  Player targeting the command
     * @return Formated command.
     */
    public static String formatCommand(String command, Player player) {
        // Fast-forward if no placeholder has to be replaced
        if (!command.contains("@"))
            return command;

        final List<? extends Player> players = Bukkit.getOnlinePlayers().stream().toList();
        final Player randomPlayer = players.get(RANDOM.nextInt(players.size()));

        // Find nearest player or self, if none is available
        Player target = player;
        if (players.size() > 1) {
            final Location location = player.getLocation();

            double distanceSquared = Double.MAX_VALUE;
            for (final Player other : players) {
                if (other == player)
                    continue;

                final double temp = other.getLocation().distanceSquared(location);
                if (temp < distanceSquared) {
                    target = other;
                    distanceSquared = temp;
                }
            }
        }

        /*
         * Values to replace
         * @p -> Player opening the egg
         * @r -> Random online player
         * @n -> Nearest other player, or self, if only one player is online
         */

        // Handle if placeholder is at the end of the command
        final String formatted;
        if (command.endsWith(" @p")) {
            formatted = command.substring(0, command.length() - 2) + player.getName();
        } else if (command.endsWith(" @r")) {
            formatted = command.substring(0, command.length() - 2) + randomPlayer.getName();
        } else if (command.endsWith(" @n")) {
            formatted = command.substring(0, command.length() - 2) + target.getName();
        } else {
            formatted = command;
        }

        // Handle inline placeholders
        return formatted
                .replace(" @p ", ' ' + player.getName() + ' ')
                .replace(" @r ", ' ' + randomPlayer.getName() + ' ')
                .replace(" @n ", ' ' + target.getName() + ' ');
    }
}
