package dev.lyphium.egghunt.inventory;

import dev.lyphium.egghunt.data.CommandEasterEggDrop;
import dev.lyphium.egghunt.data.EasterEggDrop;
import dev.lyphium.egghunt.data.ItemEasterEggDrop;
import dev.lyphium.egghunt.manager.ResourceManager;
import dev.lyphium.egghunt.util.ColorConstants;
import dev.lyphium.egghunt.util.NamespacedKeyConstants;
import dev.lyphium.egghunt.util.OneOf;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.persistence.PersistentDataContainerView;
import lombok.Getter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.translation.Argument;
import net.kyori.adventure.translation.GlobalTranslator;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Function;

@SuppressWarnings("UnstableApiUsage")
public final class DropsInventory implements InventoryHolder {

    private static final int PAGE_SIZE = 45;

    @Getter
    private final Inventory inventory;
    private final ResourceManager resourceManager;
    private final Function<UUID, Integer> dropCount;
    private final Locale locale;

    private int page;

    public DropsInventory(ResourceManager resourceManager, Function<UUID, Integer> dropCount, Locale locale) {
        this.resourceManager = resourceManager;
        this.dropCount = dropCount;
        this.locale = locale;
        this.inventory = Bukkit.createInventory(this, PAGE_SIZE + 9, Component.translatable("egghunt.inventory.drops.title"));

        setupInventory();
    }

    /**
     * Change page of drops.
     *
     * @param delta Amount of paged to switch.
     */
    public void changePage(int delta) {
        int newPage = page + delta;
        // Page can't be negative
        if (newPage < 0)
            newPage = 0;

        // Page can't exceed limit
        final int maxPages = resourceManager.getDrops().isEmpty() ? 0 : (resourceManager.getDrops().size() - 1) / PAGE_SIZE;
        if (newPage > maxPages)
            newPage = maxPages;

        page = newPage;
        setupInventory();
    }

    /**
     * Setup inventory with items.
     */
    private void setupInventory() {
        final List<EasterEggDrop> drops = resourceManager.getDrops();

        // Calculate bounds of items
        int startIndex = page * PAGE_SIZE;
        int endIndex = Math.min((page + 1) * PAGE_SIZE, drops.size());

        inventory.clear();
        for (int i = startIndex; i < endIndex; i++) {
            final EasterEggDrop drop = drops.get(i);
            switch (drop) {
                case CommandEasterEggDrop commandDrop -> {
                    final ItemStack item = new ItemStack(Material.PAPER);

                    // Add tag to enable easy deletion
                    item.editPersistentDataContainer(container -> {
                        container.set(NamespacedKeyConstants.DROP_ID_KEY, PersistentDataType.STRING, drop.id().toString());
                        container.set(NamespacedKeyConstants.COMMAND_DROP_KEY, PersistentDataType.STRING, commandDrop.command());
                    });

                    item.setData(DataComponentTypes.ITEM_NAME, Component.translatable("advMode.command", ColorConstants.HIGHLIGHT));
                    item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);

                    // Modify item to include description
                    final List<Component> lore = new ArrayList<>();

                    // Add command as core
                    lore.add(Component.text("» ", NamedTextColor.GRAY).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
                            .append(Component.translatable(commandDrop.command(), NamedTextColor.WHITE).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)));
                    lore.add(Component.empty());

                    // Add description of amount and weight
                    lore.add(GlobalTranslator.render(Component.translatable("egghunt.inventory.drops.weight",
                                    Argument.numeric("weight", drop.weight()))
                            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE), locale));

                    final String probability = String.format(Locale.ENGLISH, "%.3f", 100.0 * drop.weight() / resourceManager.getTotalWeight());
                    lore.add(GlobalTranslator.render(Component.translatable("egghunt.inventory.drops.probability",
                                    Argument.string("probability", probability))
                            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE), locale));
                    lore.add(GlobalTranslator.render(Component.translatable("egghunt.inventory.drops.count",
                                    Argument.numeric("count", dropCount.apply(drop.id())))
                            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE), locale));

                    lore.add(Component.empty());

                    // Add description on how to delete it
                    lore.add(GlobalTranslator.render(Component.translatable("egghunt.inventory.eggs.delete")
                            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE), locale));

                    item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));

                    inventory.setItem(i - startIndex, item);
                }
                case ItemEasterEggDrop itemDrop -> {
                    final ItemStack item = itemDrop.item().asOne();

                    // Add tag to enable easy deletion
                    item.editPersistentDataContainer(container -> container.set(NamespacedKeyConstants.DROP_ID_KEY, PersistentDataType.STRING, drop.id().toString()));

                    // Modify item to include description
                    final List<Component> lore = item.hasData(DataComponentTypes.LORE)
                            ? new ArrayList<>(Objects.requireNonNull(item.getData(DataComponentTypes.LORE)).lines())
                            : new ArrayList<>();

                    if (!lore.isEmpty())
                        lore.add(Component.empty());

                    // Add description of amount and weight
                    lore.add(GlobalTranslator.render(Component.translatable("egghunt.inventory.drops.amount",
                                    Argument.numeric("minimum", itemDrop.minimumAmount()),
                                    Argument.numeric("maximum", itemDrop.maximumAmount()))
                            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE), locale));
                    lore.add(GlobalTranslator.render(Component.translatable("egghunt.inventory.drops.weight",
                                    Argument.numeric("weight", drop.weight()))
                            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE), locale));

                    final String probability = String.format(Locale.ENGLISH, "%.3f", 100.0 * drop.weight() / resourceManager.getTotalWeight());
                    lore.add(GlobalTranslator.render(Component.translatable("egghunt.inventory.drops.probability",
                                    Argument.string("probability", probability))
                            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE), locale));
                    lore.add(GlobalTranslator.render(Component.translatable("egghunt.inventory.drops.count",
                                    Argument.numeric("count", dropCount.apply(drop.id())))
                            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE), locale));

                    lore.add(Component.empty());

                    // Add description on how to delete it
                    lore.add(GlobalTranslator.render(Component.translatable("egghunt.inventory.eggs.delete")
                            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE), locale));

                    item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));

                    inventory.setItem(i - startIndex, item);
                }
            }
        }

        // Add page switching items
        final ItemStack previous = new ItemStack(Material.ARROW);
        previous.setData(DataComponentTypes.ITEM_NAME, Component.translatable("spectatorMenu.previous_page", NamedTextColor.GRAY));
        inventory.setItem(PAGE_SIZE, previous);

        final ItemStack next = new ItemStack(Material.ARROW);
        next.setData(DataComponentTypes.ITEM_NAME, Component.translatable("spectatorMenu.next_page", NamedTextColor.GRAY));
        inventory.setItem(PAGE_SIZE + 8, next);
    }

    /**
     * Get the item or command from the drop at the slot.
     *
     * @param slot Slot if the drop
     * @return Item or command with from the slot.
     */
    public @Nullable OneOf<ItemStack, String> getDrop(int slot) {
        ItemStack item = inventory.getItem(slot);
        if (item == null || slot < 0 || slot >= PAGE_SIZE)
            return null;

        // Check if Command, then return command string
        final PersistentDataContainerView container = item.getPersistentDataContainer();
        if (container.has(NamespacedKeyConstants.COMMAND_DROP_KEY)) {
            return OneOf.ofSecond(Objects.requireNonNull(container.get(NamespacedKeyConstants.COMMAND_DROP_KEY, PersistentDataType.STRING)));
        }

        // Otherwise cleanup item
        item = item.clone();
        cleanupItem(item);

        return OneOf.ofFirst(item);
    }

    /**
     * Remove the drop from the pool.
     *
     * @param slot Slot of the drop
     * @return Item of the drop, or nothing if it was a command.
     */
    public @Nullable ItemStack removeDrop(int slot) {
        ItemStack item = inventory.getItem(slot);
        if (item == null || slot < 0 || slot >= PAGE_SIZE)
            return null;

        // Get id of drop
        final PersistentDataContainerView container = item.getPersistentDataContainer();
        final String id = container.get(NamespacedKeyConstants.DROP_ID_KEY, PersistentDataType.STRING);
        final UUID uuid = UUID.fromString(Objects.requireNonNull(id));

        // Remove drop with matching id
        resourceManager.removeDrop(uuid);
        setupInventory();

        // If drop was command, return nothing
        if (container.has(NamespacedKeyConstants.COMMAND_DROP_KEY))
            return null;

        cleanupItem(item);

        return item;
    }

    /**
     * Remove lore and tag from item.
     *
     * @param item Item to clean up
     */
    private void cleanupItem(ItemStack item) {
        item.editPersistentDataContainer(c -> c.remove(NamespacedKeyConstants.DROP_ID_KEY));

        final List<Component> lore = new ArrayList<>(Objects.requireNonNull(item.getData(DataComponentTypes.LORE)).lines());
        for (int i = 0; i < 6; i++)
            lore.removeLast();
        if (!lore.isEmpty())
            lore.removeLast();

        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
    }
}
