package dev.lyphium.egghunt.manager;

import dev.lyphium.egghunt.data.CommandEasterEggDrop;
import dev.lyphium.egghunt.data.EasterEggDrop;
import dev.lyphium.egghunt.data.EntityMode;
import dev.lyphium.egghunt.data.ItemEasterEggDrop;
import lombok.AccessLevel;
import lombok.Getter;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.minimessage.translation.MiniMessageTranslationStore;
import net.kyori.adventure.translation.GlobalTranslator;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.BlockType;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

@Getter
public final class ResourceManager {

    /**
     * Saving delay.
     */
    public static final int SAVE_DELAY = 20 * 2;
    private static final UUID EMPTY_ID = new UUID(0, 0);

    @Getter(AccessLevel.NONE)
    private final JavaPlugin plugin;
    @Getter(AccessLevel.NONE)
    private final Random random = new Random(System.currentTimeMillis());

    private final Set<BlockType> validBlocks = new HashSet<>();
    private final List<ItemStack> eggs = new ArrayList<>();

    private int totalWeight;
    private final List<EasterEggDrop> drops = new ArrayList<>();

    private Sound spawnSound, openSound, leaderboardSound, breakSound, pickupSound;

    private int minimumRange, maximumRange;
    private int minimumDuration, maximumDuration;
    private int lifetime;
    private int minimumLocations;

    private EntityMode entityMode = EntityMode.ITEM;

    private int leaderboardSize, milestone;

    private int rainRadius, rainOffset, rainAmount;
    private double rainBreakProbability;

    @Nullable
    private BukkitTask saveTask;

    private String languageOverride = "none";
    @Nullable
    private MiniMessageTranslationStore translationStore;

    public ResourceManager(JavaPlugin plugin) {
        this.plugin = plugin;

        spawnSound = Sound.sound(org.bukkit.Sound.BLOCK_SNIFFER_EGG_PLOP, Sound.Source.NEUTRAL, 1.0f, 1.0f);
        openSound = Sound.sound(org.bukkit.Sound.BLOCK_SNIFFER_EGG_CRACK, Sound.Source.NEUTRAL, 1.0f, 1.0f);
        leaderboardSound = Sound.sound(org.bukkit.Sound.ENTITY_FIREWORK_ROCKET_TWINKLE_FAR, Sound.Source.NEUTRAL, 1.0f, 1.0f);
        breakSound = Sound.sound(org.bukkit.Sound.ENTITY_TURTLE_EGG_BREAK, Sound.Source.NEUTRAL, 1.0f, 1.0f);
        pickupSound = Sound.sound(org.bukkit.Sound.ENTITY_ITEM_PICKUP, Sound.Source.NEUTRAL, 0.5F, 0.8F);
    }

    /**
     * Get random Easter egg item from pool.
     *
     * @return Random Easter egg item.
     */
    public ItemStack getRandomEgg() {
        if (eggs.isEmpty()) {
            // Backup if no eggs are registered
            return new ItemStack(Material.EGG);
        } else {
            return eggs.get(random.nextInt(eggs.size())).clone();
        }
    }

    /**
     * Add a new Easter egg item to the pool.
     *
     * @param item Easter egg item to add
     */
    public void addEgg(ItemStack item) {
        eggs.add(item);
        saveResources();
    }

    /**
     * Remove an Easter egg item from the pool.
     *
     * @param item Easter egg item to add
     */
    public void removeEgg(ItemStack item) {
        eggs.remove(item);
        saveResources();
    }

    /**
     * Check if the provided type (block) is a valid spawn location.
     *
     * @param type Material (block) to check
     * @return {@code true} if type is valid.
     */
    public boolean checkIfValidBlock(BlockType type) {
        return validBlocks.contains(type);
    }

    /**
     * Get random drop.
     *
     * @return Random drop from pool.
     */
    public EasterEggDrop getRandomDrop() {
        // Check if at least one item is registered
        if (totalWeight == 0)
            // Backup if no drops are registered
            return new ItemEasterEggDrop(EMPTY_ID, new ItemStack(Material.COOKIE), 1, 1, 1);

        int index = random.nextInt(totalWeight);

        // Find drop where the index is smaller the weight
        for (final EasterEggDrop drop : drops) {
            if (index < drop.weight()) {
                return drop;
            }

            index -= drop.weight();
        }

        // Should never happen
        throw new IllegalStateException("No drop found");
    }

    /**
     * Add a new drop to the pool.
     *
     * @param drop Drop to be added
     */
    public void addDrop(EasterEggDrop drop) {
        drops.add(drop);

        // Sort drops by weight
        drops.sort(Comparator.comparingInt(EasterEggDrop::weight).reversed());

        // Calculate sum of all weight of all drops for drop change
        totalWeight = drops.stream().mapToInt(EasterEggDrop::weight).sum();

        saveResources();
    }

    /**
     * Remove drop by id from pool
     *
     * @param uuid ID of the drop
     */
    public void removeDrop(UUID uuid) {
        // Remove matching drop
        drops.removeIf(drop -> drop.id().equals(uuid));

        // Calculate sum of all weight of all drops for drop change
        totalWeight = drops.stream().mapToInt(EasterEggDrop::weight).sum();

        saveResources();
    }

    /**
     * Load all resources, including main config, eggs and drops from files.
     */
    public void loadResources() {
        // Save default config
        plugin.saveDefaultConfig();
        plugin.reloadConfig();

        // Load configs
        final FileConfiguration config = plugin.getConfig();
        final FileConfiguration eggsConfig = loadConfig("eggs.yml");
        final FileConfiguration dropsConfig = loadConfig("drops.yml");

        // Load language override settings
        languageOverride = config.getString("LanguageOverride", "none");

        // Load entity mode
        entityMode = EntityMode.fromName(config.getString("Mode", "Item"));

        // Load range values
        minimumRange = config.getInt("Spawn.Range.Minimum", 10);
        maximumRange = config.getInt("Spawn.Range.Maximum", 50);

        // Load range duration
        minimumDuration = toSeconds(config.getString("Spawn.Duration.Minimum", "00:15:00"));
        maximumDuration = toSeconds(config.getString("Spawn.Duration.Maximum", "00:30:00"));

        // Load lifetime
        lifetime = toSeconds(config.getString("Spawn.Lifetime", "00:05:00"));

        // Load minimum locations
        minimumLocations = config.getInt("Spawn.Locations", 5);

        // Load statistic settings
        leaderboardSize = config.getInt("Statistic.Leaderboard", 5);
        milestone = config.getInt("Statistic.Milestone", 100);

        // Load rain settings
        rainRadius = config.getInt("Rain.Radius", 8);
        rainOffset = config.getInt("Rain.Offset", 30);
        rainAmount = config.getInt("Rain.Amount", 100);
        rainBreakProbability = config.getDouble("Rain.Breaking", 0.95);

        // Load sounds
        spawnSound = Sound.sound(
                Objects.requireNonNull(NamespacedKey.fromString(config.getString("Sound.Spawn.Id", "minecraft:block.sniffer_egg.plop"))),
                Sound.Source.NAMES.valueOr(config.getString("Sound.Spawn.Source", "neutral"), Sound.Source.NEUTRAL),
                (float) config.getDouble("Sound.Spawn.Volume", 1.0),
                (float) config.getDouble("Sound.Spawn.Pitch", 1.0)
        );

        openSound = Sound.sound(
                Objects.requireNonNull(NamespacedKey.fromString(config.getString("Sound.Open.Id", "minecraft:bock.sniffer_egg.hatch"))),
                Sound.Source.NAMES.valueOr(config.getString("Sound.Open.Source", "neutral"), Sound.Source.NEUTRAL),
                (float) config.getDouble("Sound.Open.Volume", 1.0),
                (float) config.getDouble("Sound.Open.Pitch", 1.0)
        );

        leaderboardSound = Sound.sound(
                Objects.requireNonNull(NamespacedKey.fromString(config.getString("Sound.Leaderboard.Id", "minecraft:entity.firework_rocket.blast"))),
                Sound.Source.NAMES.valueOr(config.getString("Sound.Leaderboard.Source", "neutral"), Sound.Source.NEUTRAL),
                (float) config.getDouble("Sound.Leaderboard.Volume", 1.0),
                (float) config.getDouble("Sound.Leaderboard.Pitch", 1.0)
        );

        breakSound = Sound.sound(
                Objects.requireNonNull(NamespacedKey.fromString(config.getString("Sound.Break.Id", "minecraft:entity.turtle.egg_break"))),
                Sound.Source.NAMES.valueOr(config.getString("Sound.Break.Source", "neutral"), Sound.Source.NEUTRAL),
                (float) config.getDouble("Sound.Break.Volume", 1.0),
                (float) config.getDouble("Sound.Break.Pitch", 1.0)
        );

        pickupSound = Sound.sound(
                Objects.requireNonNull(NamespacedKey.fromString(config.getString("Sound.Pickup.Id", "minecraft:entity.item.pickup"))),
                Sound.Source.NAMES.valueOr(config.getString("Sound.Pickup.Source", "neutral"), Sound.Source.NEUTRAL),
                (float) config.getDouble("Sound.Pickup.Volume", 0.5),
                (float) config.getDouble("Sound.Pickup.Pitch", 0.8)
        );

        // Load valid blocks for eggs
        validBlocks.clear();
        for (final String material : Objects.requireNonNull(config.getStringList("Locations"))) {
            final BlockType type = Registry.BLOCK.get(Objects.requireNonNull(NamespacedKey.fromString(material)));
            if (type == null) {
                plugin.getLogger().log(Level.WARNING, "Unknown block type " + material);
            } else {
                validBlocks.add(type);
            }
        }

        // Load Items for eggs
        eggs.clear();
        for (final String o : eggsConfig.getStringList("Eggs")) {
            try {
                eggs.add(Bukkit.getItemFactory().createItemStack(o));
            } catch (final Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Could not load egg " + o, ex);
            }
        }

        boolean save = false;

        // Load Item drops from eggs
        drops.clear();
        for (final Object o : dropsConfig.getList("Items", List.of())) {
            if (!(o instanceof Map<?, ?> map))
                continue;

            final String item = map.get("Item") instanceof String s ? s : null;
            if (item == null)
                continue;

            final String idString = map.get("Id") instanceof String s ? s : null;
            save |= idString == null;

            UUID id;
            try {
                id = idString != null ? UUID.fromString(idString) : UUID.randomUUID();
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Replacing invalid drop id " + idString, ex);
                id = UUID.randomUUID();
                save = true;
            }

            final int minimum = map.get("Minimum") instanceof Number n ? n.intValue() : 1;
            final int maximum = map.get("Maximum") instanceof Number n ? n.intValue() : 1;
            final int weight = map.get("Weight") instanceof Number n ? n.intValue() : 1;

            try {
                drops.add(new ItemEasterEggDrop(id, Bukkit.getItemFactory().createItemStack(item), minimum, maximum, weight));
            } catch (final Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Could not load drop " + o, ex);
            }
        }

        // Load Command drops from eggs
        for (final Object o : dropsConfig.getList("Commands", List.of())) {
            if (!(o instanceof Map<?, ?> map))
                continue;

            final String command = map.get("Command") instanceof String s ? s : null;
            if (command == null)
                continue;

            final String idString = map.get("Id") instanceof String s ? s : null;
            save |= idString == null;

            UUID id;
            try {
                id = idString != null ? UUID.fromString(idString) : UUID.randomUUID();
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Replacing invalid drop id " + idString, ex);
                id = UUID.randomUUID();
                save = true;
            }

            final int weight = map.get("Weight") instanceof Number n ? n.intValue() : 1;

            drops.add(new CommandEasterEggDrop(id, command, weight));
        }

        // Sort drops by weight
        drops.sort(Comparator.comparingInt(EasterEggDrop::weight).reversed());

        // Calculate sum of all weight of all drops for drop change
        totalWeight = drops.stream().mapToInt(EasterEggDrop::weight).sum();

        registerLanguages();

        if (save)
            saveResources();
    }

    /**
     * Save resources to file. The action is done in the background, after small waiting time to enable additional edits.
     */
    public void saveResources() {
        if (saveTask != null)
            saveTask.cancel();

        // Delay saving, if multiple edits are made
        // Run saving asynchronously
        saveTask = Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, this::saveResourceHandle, SAVE_DELAY);
    }

    /**
     * Save eggs and drops to file.
     */
    private void saveResourceHandle() {
        final FileConfiguration eggsConfig = new YamlConfiguration();
        final FileConfiguration dropsConfig = new YamlConfiguration();

        eggsConfig.set("Eggs", eggs.stream()
                .map(e -> e.getType().key() + e.getItemMeta().getAsComponentString())
                .toList());

        final List<Map<String, Object>> itemDrops = new ArrayList<>();
        final List<Map<String, Object>> commandDrops = new ArrayList<>();

        for (final EasterEggDrop drop : drops) {
            switch (drop) {
                case CommandEasterEggDrop commandDrop -> {
                    final Map<String, Object> map = new LinkedHashMap<>();
                    map.put("Id", commandDrop.id().toString());
                    map.put("Command", commandDrop.command());
                    map.put("Weight", commandDrop.weight());
                    commandDrops.add(map);
                }
                case ItemEasterEggDrop itemDrop -> {
                    final Map<String, Object> map = new LinkedHashMap<>();
                    map.put("Id", itemDrop.id().toString());
                    map.put("Item", itemDrop.item().getType().key() + itemDrop.item().getItemMeta().getAsComponentString());
                    map.put("Minimum", itemDrop.minimumAmount());
                    map.put("Maximum", itemDrop.maximumAmount());
                    map.put("Weight", itemDrop.weight());
                    itemDrops.add(map);
                }
            }
        }

        dropsConfig.set("Items", itemDrops);
        dropsConfig.set("Commands", commandDrops);

        // Save configs
        try {
            final File eggsFile = new File(plugin.getDataFolder(), "eggs.yml");
            final File dropsFile = new File(plugin.getDataFolder(), "drops.yml");

            eggsConfig.save(eggsFile);
            dropsConfig.save(dropsFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save configs");
        }
    }

    /**
     * Register languages from language files.
     */
    private void registerLanguages() {
        if (translationStore != null)
            GlobalTranslator.translator().removeSource(translationStore);

        translationStore = MiniMessageTranslationStore.create(Key.key("egghunt"));
        translationStore.defaultLocale(languageOverride.equals("german") ? Locale.GERMAN : Locale.ENGLISH);

        if (languageOverride.equals("german")) {
            final ResourceBundle bundle = ResourceBundle.getBundle("egghunt", Locale.GERMAN);
            translationStore.registerAll(Locale.GERMAN, bundle, true);
        } else if (languageOverride.equals("english")) {
            final ResourceBundle bundle = ResourceBundle.getBundle("egghunt", Locale.ENGLISH);
            translationStore.registerAll(Locale.ENGLISH, bundle, true);
        } else {
            ResourceBundle bundle = ResourceBundle.getBundle("egghunt", Locale.ENGLISH);
            translationStore.registerAll(Locale.ENGLISH, bundle, true);
            bundle = ResourceBundle.getBundle("egghunt", Locale.GERMAN);
            translationStore.registerAll(Locale.GERMAN, bundle, true);
        }

        GlobalTranslator.translator().addSource(translationStore);
    }

    /**
     * Convert time string "hh:mm:ss" to seconds.
     *
     * @param time String from which the time should be extracted
     * @return Duration in seconds.
     */
    private int toSeconds(String time) {
        final String[] parts = time.split(":");
        int seconds = 0;

        int i = 0;
        if (parts.length > 2)
            seconds += Integer.parseInt(parts[i++]) * 60 * 60;
        if (parts.length > 1)
            seconds += Integer.parseInt(parts[i++]) * 60;
        seconds += Integer.parseInt(parts[i]);

        return seconds;
    }

    /**
     * Load config from file.
     *
     * @param path Path of the config
     * @return Loaded config of the file.
     */
    private FileConfiguration loadConfig(String path) {
        // Save default config
        final File file = new File(plugin.getDataFolder(), path);
        if (!file.exists()) {
            plugin.saveResource(path, false);
        }

        return YamlConfiguration.loadConfiguration(file);
    }
}
