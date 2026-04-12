package dev.lyphium.egghunt.data;

import org.bukkit.inventory.ItemStack;

import java.util.Random;
import java.util.UUID;

/**
 * Easter egg drop with item.
 *
 * @param id            ID of the drop.
 * @param item          Possible item drop of an Easter egg.
 * @param minimumAmount Range of how many items can be dropped.
 * @param weight        Weight of this drop, compared to others.
 */
public record ItemEasterEggDrop(UUID id, ItemStack item, int minimumAmount, int maximumAmount, int weight)
        implements EasterEggDrop {

    private static final Random RANDOM = new Random(System.currentTimeMillis());

    /**
     * Create a new Easter egg drop with an item.
     *
     * @param item          Item to drop
     * @param minimumAmount The minimum amount of the item
     * @param maximumAmount The maximum amount of the item
     * @param weight        Weight of this drop, compared to others
     */
    public ItemEasterEggDrop(ItemStack item, int minimumAmount, int maximumAmount, int weight) {
        this(UUID.randomUUID(), item, minimumAmount, maximumAmount, weight);
    }

    /**
     * Create a new Easter egg drop with an item.
     *
     * @param id            ID of the drop
     * @param item          Item to drop
     * @param minimumAmount The minimum amount of the item
     * @param maximumAmount The maximum amount of the item
     * @param weight        Weight of this drop, compared to others
     */
    public ItemEasterEggDrop(UUID id, ItemStack item, int minimumAmount, int maximumAmount, int weight) {
        this.id = id;
        this.item = item.asOne();
        this.minimumAmount = minimumAmount;
        this.maximumAmount = maximumAmount;
        this.weight = Math.max(1, weight);
    }

    @Override
    public ItemStack item() {
        return item.clone();
    }

    /**
     * Get the item with a random amount between inclusive {@code minimumAmount} and {@code maximumAmount}.
     *
     * @return Item with random amount.
     */
    public ItemStack getRandomItemAmount() {
        return item.asQuantity(RANDOM.nextInt(minimumAmount, maximumAmount + 1));
    }
}
