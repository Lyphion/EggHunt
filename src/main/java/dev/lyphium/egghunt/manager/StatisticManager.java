package dev.lyphium.egghunt.manager;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public final class StatisticManager {

    /**
     * Comparer to sort list of ranking (highest score first)
     */
    private static final Comparator<Pair<UUID, Integer>> COMPARATOR = Comparator
            .comparingInt((Pair<UUID, Integer> e) -> -e.getRight())
            .thenComparing(Pair::getLeft);

    /**
     * Period after which the statistics are saved. (If something changed)
     */
    private static final int SAVE_PERIOD = 60 * 20;

    private final JavaPlugin plugin;

    /**
     * Lookup for the score of all players.
     */
    private final Map<UUID, Integer> statistics = new HashMap<>();

    /**
     * Sorted list, where the index is the rank.
     */
    private final List<Pair<UUID, Integer>> ranking = new ArrayList<>();

    /**
     * Lock to ensure concurrent operation.
     */
    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    /**
     * Whether the statistics have changed.
     */
    private boolean changed;

    public StatisticManager(JavaPlugin plugin) {
        this.plugin = plugin;

        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::saveStatistics, SAVE_PERIOD, SAVE_PERIOD);
    }

    /**
     * Add points to a player.
     *
     * @param uuid   UUID of the player for whom the points should be added
     * @param points Amount of points to add
     * @return New amount of points.
     */
    public int addPoints(UUID uuid, int points) {
        lock.writeLock().lock();

        try {
            // Update total points
            final int total = statistics.merge(uuid, points, Integer::sum);

            // Remove old ranking entry (if exists)
            final int oldIndex = Collections.binarySearch(ranking, Pair.of(uuid, total - points), COMPARATOR);
            if (oldIndex >= 0)
                ranking.remove(oldIndex);

            // Add new ranking entry
            final Pair<UUID, Integer> element = Pair.of(uuid, total);
            final int newIndex = Collections.binarySearch(ranking, element, COMPARATOR);
            ranking.add(~newIndex, element);
            changed = true;

            return total;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Get statistic of player as a pair of rank and points.
     *
     * @param uuid UUID of the player from whom the statistics should be loaded
     * @return Statistic of the player.
     */
    public Pair<Integer, Integer> getStatistic(UUID uuid) {
        lock.readLock().lock();

        try {
            final int points = statistics.getOrDefault(uuid, 0);

            // If no points are scored -> no ranking
            if (points == 0)
                return Pair.of(-1, 0);

            // Get ranking of player by the index in ranking
            int rank = Collections.binarySearch(ranking, Pair.of(uuid, points), COMPARATOR);
            for (int i = rank - 1; i >= 0; i--) {
                if (ranking.get(i).getRight() != rank)
                    break;

                rank--;
            }

            return Pair.of(rank + 1, points);
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * Calculate the total amount of points for all players.
     *
     * @return Total amount of points.
     */
    public int getTotalPoints() {
        lock.readLock().lock();

        try {
            return ranking.stream().mapToInt(Pair::getRight).sum();
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * Get leaderboard of highest points.
     *
     * @param count Amount of players to query
     * @return List of top players.
     */
    public List<Pair<String, Integer>> getLeaderboard(int count) {
        lock.readLock().lock();

        final List<CompletableFuture<Pair<String, Integer>>> futures;
        try {
            //noinspection NullableProblems
            futures = ranking.stream()
                    .limit(count)
                    .map(e -> getName(e.getLeft())
                            .thenApply(n -> Pair.of(Objects.requireNonNullElse(n, "ERROR"), e.getRight())))
                    .toList();
        } finally {
            lock.readLock().unlock();
        }

        return futures.stream()
                .map(CompletableFuture::join)
                .toList();
    }

    /**
     * Load statistic from file.
     */
    public void loadStatistics() {
        lock.writeLock().lock();

        // Save default config
        final File file = new File(plugin.getDataFolder(), "statistics.yml");
        var config = YamlConfiguration.loadConfiguration(file);

        try {
            // Clear old statistic
            statistics.clear();
            ranking.clear();

            // Load new values
            for (final String key : config.getKeys(false)) {
                final UUID uuid = UUID.fromString(key);
                final int points = config.getInt(key);

                statistics.put(uuid, points);
                ranking.add(Pair.of(uuid, points));
            }

            // Recalculate ranking
            ranking.sort(COMPARATOR);
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Save statistic to file.
     */
    public void saveStatistics() {
        // If nothing changed -> nothing to do
        if (!changed)
            return;

        lock.readLock().lock();
        final YamlConfiguration config = new YamlConfiguration();

        try {
            for (final Map.Entry<UUID, Integer> entry : statistics.entrySet()) {
                config.set(entry.getKey().toString(), entry.getValue());
            }
        } finally {
            lock.readLock().unlock();
        }

        // Save configs
        try {
            final File file = new File(plugin.getDataFolder(), "statistics.yml");
            config.save(file);
            changed = false;
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save statistics");
        }
    }

    /**
     * Get name of player by uuid.
     *
     * @param uuid UUID of player.
     * @return Optional name of the player.
     */
    public static CompletableFuture<@Nullable String> getName(UUID uuid) {
        final Player player = Bukkit.getPlayer(uuid);
        if (player != null)
            return CompletableFuture.completedFuture(player.getName());

        return getGameProfile(uuid).thenApply(p -> {
            if (p != null) {
                return p.getName();
            }

            final OfflinePlayer other = Bukkit.getOfflinePlayer(uuid);
            return other.getName() != null && !other.getName().isEmpty() ? other.getName() : null;
        });
    }

    @SuppressWarnings("UnstableApiUsage")
    public static CompletableFuture<@Nullable PlayerProfile> getGameProfile(UUID uuid) {
        return ResolvableProfile.resolvableProfile().uuid(uuid).build().resolve().thenApply(p -> p.isComplete() ? p : null);
    }

}
