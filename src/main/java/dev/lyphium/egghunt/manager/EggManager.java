package dev.lyphium.egghunt.manager;

import dev.lyphium.egghunt.util.NamespacedKeyConstants;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.persistence.PersistentDataContainerView;
import lombok.Getter;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.translation.Argument;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockType;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.craftbukkit.entity.CraftItem;
import org.bukkit.entity.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public final class EggManager {

    public static final Component USAGE_DESCRIPTION = Component.translatable("tutorial.socialInteractions.description", NamedTextColor.GRAY,
                    Component.keybind("key.sneak").append(Component.text("+")).append(Component.keybind("key.mouse.left")))
            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);

    public static final Vector ARMOR_STAND_OFFSET = new Vector(0, 1.67, 0);

    /**
     * Period after which the statistics are saved. (If something changed)
     */
    private static final int SAVE_PERIOD = 60 * 20;

    private final JavaPlugin plugin;
    private final ResourceManager resourceManager;
    private final StatisticManager statisticManager;

    /**
     * Collection of next valid time (cooldown) to spawn an egg for a player.
     */
    private final Map<UUID, Long> nextSpawns = new HashMap<>();

    /**
     * Collection of items to remove when hitting the ground.
     */
    private final List<UUID> rainItems = new ArrayList<>();

    /**
     * Collection of natural eggs.
     */
    private final List<UUID> eggs = new ArrayList<>();

    private final Random random = new Random(System.currentTimeMillis());

    /**
     * Whether random eggs will spawn.
     */
    @Getter
    private boolean active;

    /**
     * Collection of players for whom no eggs will spawn, or notifications are displayed.
     */
    @Getter
    private final Set<UUID> blacklist = new HashSet<>();

    /**
     * Amount of times some drop was produced.
     */
    @Getter
    private final Map<UUID, Integer> dropCount = new HashMap<>();

    /**
     * Lock to ensure concurrent operation.
     */
    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    /**
     * Whether the statistics have changed.
     */
    private boolean changed;

    public EggManager(JavaPlugin plugin, ResourceManager resourceManager, StatisticManager statisticManager) {
        this.plugin = plugin;
        this.resourceManager = resourceManager;
        this.statisticManager = statisticManager;

        Bukkit.getScheduler().runTaskTimer(plugin, this::handleSpawnUpdate, 20, 20);
        Bukkit.getScheduler().runTaskTimer(plugin, this::handleEggUpdate, 2, 2);
        Bukkit.getScheduler().runTaskTimer(plugin, this::handleRainingItems, 1, 1);
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::saveStatistics, SAVE_PERIOD, SAVE_PERIOD);

        setActive(true);
    }

    /**
     * Set if random eggs will spawn.
     *
     * @param active State of the spawning.
     */
    public void setActive(boolean active) {
        nextSpawns.clear();
        this.active = active;
    }

    /**
     * Spawn a new egg around a position.
     *
     * @param location Center of the spawning area
     * @return {@code true} if egg was spawned
     */
    public boolean spawn(Location location) {
        return spawn(location, false, false);
    }

    /**
     * Spawn a new egg around a position.
     *
     * @param location Center of the spawning area
     * @param fake     Whether the egg is fake
     * @return {@code true} if egg was spawned
     */
    public boolean spawn(Location location, boolean ignoreMinimum, boolean fake) {
        // Get spawning space, if none was found to nothing
        final Location spawn = findSpawnLocation(location, ignoreMinimum);
        if (spawn == null)
            return false;

        final ItemStack item = createItemStack();
        spawnEggEntity(spawn, item, fake, false, false);

        // Notify players around
        for (final Player player : spawn.getWorld().getNearbyPlayers(spawn, resourceManager.getMaximumRange())) {
            // Skip blacklisted players
            if (blacklist.contains(player.getUniqueId()) && !fake)
                continue;

            player.playSound(resourceManager.getSpawnSound(), Sound.Emitter.self());
            player.sendActionBar(Component.translatable("egghunt.spawn.egg"));
        }

        return true;
    }

    /**
     * Spawn a cloud of Easter eggs.
     *
     * @param location Center below the cloud
     */
    public void rain(Location location) {
        final Location center = location.clone().add(0, resourceManager.getRainOffset(), 0);
        final World world = location.getWorld();
        final int radius = resourceManager.getRainRadius();

        new BukkitRunnable() {
            static final int delay = 5;
            int count = -20;

            @Override
            public void run() {
                if (count >= resourceManager.getRainAmount() * delay) {
                    cancel();
                    return;
                }

                world.spawnParticle(Particle.CLOUD, center, 5 * radius * radius, radius, 0, radius, 0);

                count++;
                if (count <= 0 || count % delay != 0)
                    return;

                final double r = radius * Math.sqrt(random.nextDouble());
                final double theta = random.nextDouble() * Math.PI * 2;

                final Location spawn = center.clone().add(r * Math.cos(theta), 0, r * Math.sin(theta));
                final boolean breakable = random.nextDouble() < resourceManager.getRainBreakProbability();

                // Create Easter egg
                final ItemStack item = createItemStack();
                final Entity entity = spawnEggEntity(spawn, item, false, breakable, true);

                // Add entity to raining list
                rainItems.add(entity.getUniqueId());
            }
        }.runTaskTimer(plugin, 2, 2);
    }

    /**
     * Reset cooldown time, when a new egg spawns around player.
     *
     * @param uuid Player to reset
     */
    public void resetSpawnTimer(UUID uuid) {
        final int minimumDuration = resourceManager.getMinimumDuration();
        final int maximumDuration = resourceManager.getMaximumDuration();

        // Find random time in duration range
        long duration = random.nextLong(minimumDuration, maximumDuration + 1);
        nextSpawns.put(uuid, System.currentTimeMillis() + duration * 1000);
    }

    /**
     * Remove all egg entities.
     */
    public void removeAllEggs() {
        for (final UUID uuid : eggs) {
            final Entity entity = Bukkit.getEntity(uuid);

            if (entity != null) {
                entity.remove();
            }
        }
    }

    /**
     * Handle pick up of an Easter egg.
     *
     * @param player    Player collecting the egg.
     * @param location  Location of the egg.
     * @param fake      Whether the egg is fake.
     * @param breakable Whether the egg will break.
     * @return {@code true} if pick up was successful.
     */
    public boolean handlePickup(Player player, Location location, boolean fake, boolean breakable) {
        // Handle fake egg
        if (fake) {
            final Firework firework = player.getWorld().spawn(location, Firework.class, f -> {
                final FireworkEffect effect = FireworkEffect.builder()
                        .withColor(Color.RED, Color.ORANGE, Color.YELLOW, Color.GREEN, Color.BLUE, Color.FUCHSIA)
                        .withFade(Color.WHITE)
                        .with(FireworkEffect.Type.BALL)
                        .withFlicker()
                        .withTrail()
                        .build();

                final FireworkMeta meta = f.getFireworkMeta();
                meta.addEffect(effect);
                meta.setPower(0);
                f.setSilent(true);
                f.setFireworkMeta(meta);
            });

            firework.detonate();
            return false;
        }

        // Handle breakable egg
        if (breakable) {
            final World world = location.getWorld();

            world.playSound(resourceManager.getBreakSound(), location.getX(), location.getY(), location.getZ());
            player.damage(1);
            return false;
        }

        // Get old rank of the player to compare it afterward.
        final UUID uniqueId = player.getUniqueId();
        final int oldRank = statisticManager.getStatistic(uniqueId).getLeft();

        // Update statistic
        final int count = statisticManager.addPoints(uniqueId, 1);

        boolean shootFirework = false;

        // Check if egg count crossed milestone
        if (count % resourceManager.getMilestone() == 0) {
            shootFirework = true;

            final Component message = Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.announcement.leaderboard.factor",
                    Argument.component("name", player.displayName()),
                    Argument.numeric("count", count)));

            // Notify all player
            Bukkit.getOnlinePlayers().forEach(p -> p.sendMessage(message));
        }

        // Check if player reached rank 1
        final int newRank = statisticManager.getStatistic(uniqueId).getLeft();
        if (newRank == 1 && oldRank != newRank) {
            shootFirework = true;

            final Component message = Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.announcement.leaderboard.change",
                    Argument.component("name", player.displayName()),
                    Argument.numeric("count", count)));

            // Notify all player
            Bukkit.getOnlinePlayers().forEach(p -> {
                p.sendMessage(message);
                p.playSound(resourceManager.getLeaderboardSound(), Sound.Emitter.self());
            });
        }

        // Check if firework should be spawned (milestone or new first place)
        if (!shootFirework)
            return true;

        player.getWorld().spawn(player.getLocation().add(0, 3, 0), Firework.class, f -> {
            final FireworkEffect effect = FireworkEffect.builder()
                    .withColor(Color.RED, Color.ORANGE, Color.YELLOW, Color.GREEN, Color.BLUE, Color.FUCHSIA)
                    .withFade(Color.WHITE)
                    .with(FireworkEffect.Type.BALL_LARGE)
                    .withFlicker()
                    .withTrail()
                    .build();

            final FireworkMeta meta = f.getFireworkMeta();

            meta.addEffect(effect);
            meta.setPower(2);
            f.setTicksToDetonate(40);
            f.setFireworkMeta(meta);
        });

        return true;
    }

    /**
     * Reset the egg spawn timer for a player.
     *
     * @param uuid ID of the player.
     */
    public void clearSpawnTimer(UUID uuid) {
        nextSpawns.remove(uuid);
    }

    /**
     * Add '1' to the count for this drop.
     *
     * @param id ID of the drop
     */
    public void receiveDrop(UUID id) {
        dropCount.merge(id, 1, Integer::sum);
        changed = true;
    }

    /**
     * Create an Easter egg item.
     *
     * @return Random Easter egg item.
     */
    @SuppressWarnings("UnstableApiUsage")
    private ItemStack createItemStack() {
        // Get random egg to spawn
        final ItemStack item = resourceManager.getRandomEgg();
        item.editPersistentDataContainer(container -> {
            // Add tags identifying the egg
            container.set(NamespacedKeyConstants.EASTER_EGG_KEY, PersistentDataType.BOOLEAN, true);
        });

        final List<Component> lore = item.hasData(DataComponentTypes.LORE)
                ? new ArrayList<>(Objects.requireNonNull(item.getData(DataComponentTypes.LORE)).lines())
                : new ArrayList<>();

        // Failsafe to only include description once
        if (!lore.contains(USAGE_DESCRIPTION)) {
            // Add usage description
            if (!lore.isEmpty())
                lore.add(Component.empty());

            lore.add(USAGE_DESCRIPTION);
            item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        }
        return item;
    }

    /**
     * Spawn the carrying entity of the item.
     *
     * @param location  Location where to spawn to item.
     * @param item      Carrying item.
     * @param fake      Whether the Easter egg is fake.
     * @param breakable Whether the Easter egg will break.
     * @param falling   Whether the entity should fall.
     * @return Spawned entity.
     */
    private Entity spawnEggEntity(Location location, ItemStack item, boolean fake, boolean breakable, boolean falling) {
        final World world = location.getWorld();

        // Spawn egg in the world
        final Entity entity = switch (resourceManager.getEntityMode()) {
            case ITEM -> world.spawn(location.clone().add(0, 0.05, 0), Item.class, i -> {
                // Set properties
                i.setVelocity(new Vector());
                i.setItemStack(item);
                i.setCanMobPickup(false);
                i.setCanPlayerPickup(true);
                i.setPersistent(false);

                // Workaround to modify lifetime of item
                final ItemEntity itemEntity = ((CraftItem) i).getHandle();
                @SuppressWarnings("resource") final Level level = itemEntity.level();
                final int despawnRate = level.paperConfig().entities.spawning.altItemDespawnRate.enabled
                        ? level.paperConfig().entities.spawning.altItemDespawnRate.items.getOrDefault(itemEntity.getItem(), level.spigotConfig.itemDespawnRate)
                        : level.spigotConfig.itemDespawnRate;

                itemEntity.age = despawnRate - resourceManager.getLifetime() * 20;
            });
            case ARMOR_STAND -> world.spawn(location.clone().subtract(ARMOR_STAND_OFFSET), ArmorStand.class, a -> {
                // Set properties
                a.setVelocity(new Vector());
                a.setItem(EquipmentSlot.HEAD, item);
                a.setInvisible(true);
                a.setInvulnerable(true);
                // a.setMarker(true);
                a.setGravity(falling);
                a.setDisabledSlots(EquipmentSlot.values());
                a.setRemoveWhenFarAway(true);
                a.setPersistent(false);
            });
        };

        if (!(entity instanceof Item))
            eggs.add(entity.getUniqueId());

        final PersistentDataContainer container = entity.getPersistentDataContainer();

        // Mark egg as natural spawned Easter egg
        container.set(NamespacedKeyConstants.NATURAL_EGG_KEY, PersistentDataType.BOOLEAN, true);

        if (fake) {
            // Mark egg as fake
            container.set(NamespacedKeyConstants.FAKE_EGG_KEY, PersistentDataType.BOOLEAN, true);
        }

        if (breakable) {
            // Mark egg as breakable Easter egg
            container.set(NamespacedKeyConstants.BREAKABLE_EGG_KEY, PersistentDataType.BOOLEAN, true);
        }

        return entity;
    }

    /**
     * Task to spawn random eggs
     */
    private void handleSpawnUpdate() {
        // Skip round if spawning is disabled
        if (!active)
            return;

        // Every player has the chance
        for (final Player player : Bukkit.getOnlinePlayers()) {
            final UUID uuid = player.getUniqueId();

            // If player is not registered -> add cooldown
            if (!nextSpawns.containsKey(uuid)) {
                resetSpawnTimer(uuid);
                continue;
            }

            // If player has cooldown -> wait
            if (nextSpawns.get(uuid) > System.currentTimeMillis())
                continue;

            // Skip blacklisted players
            if (blacklist.contains(uuid)) {
                resetSpawnTimer(uuid);
                continue;
            }

            // Spawn egg around player and reset cooldown
            spawn(player.getLocation());
            resetSpawnTimer(uuid);
        }
    }

    /**
     * Task to clean up raining items, and spawn particles.
     */
    private void handleRainingItems() {
        for (int i = rainItems.size() - 1; i >= 0; i--) {
            final UUID uuid = rainItems.get(i);
            final Entity entity = Bukkit.getEntity(uuid);

            if (entity == null || entity.isDead()) {
                rainItems.remove(i);
                continue;
            }

            final Location location = entity.getLocation();
            if (entity instanceof ArmorStand)
                location.add(ARMOR_STAND_OFFSET);

            final World world = location.getWorld();

            if (!entity.isDead() && !entity.isOnGround() && !entity.isInLava() && !entity.isInWater()) {
                world.spawnParticle(Particle.DUST, location, 1, 0, 0, 0, 0,
                        new Particle.DustOptions(Color.fromRGB(java.awt.Color.HSBtoRGB(random.nextFloat(), 1, 1) & 0xFFFFFF), 1));
                continue;
            }

            // Find block where the item should land
            final RayTraceResult result = world.rayTraceBlocks(location, new Vector(0, -1, 0), 5, FluidCollisionMode.ALWAYS, true);
            if (result != null) {
                final Vector position = result.getHitPosition();
                location.setY(position.getY());
            }

            entity.setGravity(false);
            entity.teleport(location.clone().subtract(ARMOR_STAND_OFFSET));

            if (entity.getPersistentDataContainer().has(NamespacedKeyConstants.BREAKABLE_EGG_KEY))
                entity.remove();

            world.playSound(resourceManager.getBreakSound(), location.getX(), location.getY(), location.getZ());
            world.spawnParticle(Particle.DUST, location, 50, 0.5, 0.5, 0.5, 0.1,
                    new Particle.DustOptions(Color.fromRGB(java.awt.Color.HSBtoRGB(random.nextFloat(), 1, 1) & 0xFFFFFF), 1));

            for (final Player player : world.getNearbyPlayers(location, 1)) {
                player.damage(1);
            }

            rainItems.remove(i);
        }
    }

    /**
     * Task to collect and cleanup items.
     */
    private void handleEggUpdate() {
        for (int i = eggs.size() - 1; i >= 0; i--) {
            final UUID uuid = eggs.get(i);
            final Entity entity = Bukkit.getEntity(uuid);

            if (entity == null || entity.isDead()) {
                eggs.remove(i);
                continue;
            }

            if (entity.getTicksLived() >= resourceManager.getLifetime() * 20) {
                entity.remove();
                eggs.remove(i);
                continue;
            }

            final Location location = entity.getLocation();
            if (entity instanceof ArmorStand) {
                location.add(ARMOR_STAND_OFFSET);
            }

            final World world = location.getWorld();
            for (final Player player : world.getNearbyPlayers(location, 0.5)) {
                final ItemStack egg = switch (entity) {
                    case Item item -> item.getItemStack();
                    case ArmorStand armorStand -> armorStand.getItem(EquipmentSlot.HEAD);
                    default -> ItemStack.empty();
                };

                if (egg.isEmpty()) {
                    eggs.remove(i);
                    entity.remove();
                    break;
                }

                final PersistentDataContainerView container = entity.getPersistentDataContainer();
                final boolean fake = container.has(NamespacedKeyConstants.FAKE_EGG_KEY);
                final boolean breakable = container.has(NamespacedKeyConstants.BREAKABLE_EGG_KEY);

                final boolean success = handlePickup(player, location, fake, breakable);
                if (success) {
                    player.playSound(resourceManager.getPickupSound(), Sound.Emitter.self());

                    final Map<Integer, ItemStack> remaining = player.getInventory().addItem(egg);
                    for (final ItemStack remainingItem : remaining.values()) {
                        world.dropItemNaturally(location, remainingItem, item -> item.setOwner(player.getUniqueId()));
                    }
                }

                eggs.remove(i);
                entity.remove();
                break;
            }
        }
    }

    /**
     * Find valid spawn location for an egg around position.
     *
     * @param center        Center of the search
     * @param ignoreMinimum Ignore minimum amount.
     * @return Valid spawning location for the egg or {@code null} if none was found
     */
    private @Nullable Location findSpawnLocation(Location center, boolean ignoreMinimum) {
        final World world = center.getWorld();
        final List<Location> locations = new ArrayList<>();

        final int cx = center.getBlockX();
        final int cy = center.getBlockY();
        final int cz = center.getBlockZ();
        final int maxRadius = resourceManager.getMaximumRange();

        // Search every clock around center
        for (int dx = -maxRadius; dx <= maxRadius; dx++) {
            final int x = cx + dx;
            for (int dy = -maxRadius; dy <= maxRadius; dy++) {
                final int y = cy + dy;
                for (int dz = -maxRadius; dz <= maxRadius; dz++) {
                    final int z = cz + dz;

                    // Check if block is in range
                    if (!validDistance(cx, cy, cz, x, y, z))
                        continue;

                    // Check if block is valid
                    final Block block = world.getBlockAt(x, y, z);
                    final BlockType type = block.getType().asBlockType();
                    if (type == null || !resourceManager.checkIfValidBlock(type))
                        continue;

                    // Add block to valid locations
                    locations.add(block.getLocation().add(0.5, 0.0, 0.5));
                }
            }
        }

        // Check if no location was found or not enough -> early exit
        if (locations.isEmpty() || locations.size() < resourceManager.getMinimumLocations() && !ignoreMinimum)
            return null;

        // Choose random location from options
        final Location location = locations.get(random.nextInt(locations.size()));

        // Move location down to next nearest block
        final RayTraceResult result = world.rayTraceBlocks(location, new Vector(0, -1, 0), 5, FluidCollisionMode.ALWAYS, true);
        if (result != null) {
            final Vector position = result.getHitPosition();
            location.setY(position.getY());
        }

        return location;
    }

    /**
     * Check if locations are close enough together.
     *
     * @param x1 X-Coordinate of first position
     * @param y1 Y-Coordinate of first position
     * @param z1 Z-Coordinate of first position
     * @param x2 X-Coordinate of second position
     * @param y2 Y-Coordinate of second position
     * @param z2 Z-Coordinate of second position
     * @return {@code true} if positions are close enough.
     */
    private boolean validDistance(int x1, int y1, int z1, int x2, int y2, int z2) {
        final long dx = x2 - x1;
        final long dy = y2 - y1;
        final long dz = z2 - z1;

        final long distanceSquare = dx * dx + dy * dy + dz * dz;
        final int minDistanceSquare = resourceManager.getMinimumRange() * resourceManager.getMinimumRange();
        final int maxDistanceSquare = resourceManager.getMaximumRange() * resourceManager.getMaximumRange();

        return distanceSquare >= minDistanceSquare && distanceSquare <= maxDistanceSquare;
    }

    /**
     * Load statistic from file.
     */
    public void loadStatistics() {
        lock.writeLock().lock();

        // Save default config
        final File file = new File(plugin.getDataFolder(), "drop_statistics.yml");
        var config = YamlConfiguration.loadConfiguration(file);

        try {
            // Clear old statistic
            dropCount.clear();

            // Load new values
            for (final String key : config.getKeys(false)) {
                final UUID uuid = UUID.fromString(key);
                final int count = config.getInt(key);

                dropCount.put(uuid, count);
            }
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
            for (final Map.Entry<UUID, Integer> entry : dropCount.entrySet()) {
                config.set(entry.getKey().toString(), entry.getValue());
            }
        } finally {
            lock.readLock().unlock();
        }

        // Save configs
        try {
            final File file = new File(plugin.getDataFolder(), "drop_statistics.yml");
            config.save(file);
            changed = false;
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save configs");
        }
    }
}
