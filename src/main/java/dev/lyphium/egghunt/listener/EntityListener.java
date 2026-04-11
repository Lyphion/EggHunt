package dev.lyphium.egghunt.listener;

import dev.lyphium.egghunt.data.EasterEggDrop;
import dev.lyphium.egghunt.manager.EggManager;
import dev.lyphium.egghunt.manager.ResourceManager;
import dev.lyphium.egghunt.util.NamespacedKeyConstants;
import io.papermc.paper.persistence.PersistentDataContainerView;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.Random;

public final class EntityListener implements Listener {

    private final Random random = new Random(System.currentTimeMillis());

    private final ResourceManager resourceManager;
    private final EggManager eggManager;

    public EntityListener(
            ResourceManager resourceManager,
            EggManager eggManager
    ) {
        this.resourceManager = resourceManager;
        this.eggManager = eggManager;
    }

    @EventHandler
    private void onQuit(PlayerQuitEvent event) {
        eggManager.clearSpawnTimer(event.getPlayer().getUniqueId());
    }

    @EventHandler
    private void onItemPickup(EntityPickupItemEvent event) {
        final Item item = event.getItem();
        final PersistentDataContainerView container = item.getPersistentDataContainer();

        // Check if item was an egg
        if (!container.has(NamespacedKeyConstants.NATURAL_EGG_KEY))
            return;

        // Only allow players to pick it up
        if (!(event.getEntity() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }

        final boolean fake = container.has(NamespacedKeyConstants.FAKE_EGG_KEY);
        final boolean breakable = container.has(NamespacedKeyConstants.BREAKABLE_EGG_KEY);

        final boolean success = eggManager.handlePickup(player, item.getLocation(), fake, breakable);
        if (!success) {
            item.setItemStack(ItemStack.empty());
        }
    }

    @EventHandler
    private void onInventoryPickup(InventoryPickupItemEvent event) {
        final Item item = event.getItem();

        // Only player should be able to pick up egg
        final PersistentDataContainerView container = item.getPersistentDataContainer();
        if (!container.has(NamespacedKeyConstants.NATURAL_EGG_KEY))
            return;

        event.setCancelled(true);
    }

    @EventHandler
    private void onInteract(PlayerInteractEvent event) {
        final ItemStack item = event.getItem();

        // We only care for eggs
        if (item == null || !item.getPersistentDataContainer().has(NamespacedKeyConstants.EASTER_EGG_KEY))
            return;

        // Only left-click+shift is relevant, everything else should not work
        final Player player = event.getPlayer();
        if (event.getAction().isRightClick()) {
            event.setUseItemInHand(Event.Result.DENY);
            return;
        }

        if (!event.getAction().isLeftClick() || !player.isSneaking())
            return;

        event.setUseItemInHand(Event.Result.DENY);

        // Remove 1 egg from inventory
        if (player.getGameMode() != GameMode.CREATIVE) {
            item.setAmount(item.getAmount() - 1);
        }
        // Player sound indicating usage
        player.playSound(resourceManager.getOpenSound(), Sound.Emitter.self());

        // Get drop of the egg
        final EasterEggDrop drop = resourceManager.getRandomDrop();

        // Handle item drop
        if (drop.getItemDrop() != null) {
            // Create and give item drop
            final int amount = random.nextInt(drop.getMinimumAmount(), drop.getMaximumAmount() + 1);
            final ItemStack dropItem = drop.getItemDrop().asQuantity(amount);

            // If player has no space in the inventory, drop it
            final Map<Integer, ItemStack> remaining = player.getInventory().addItem(dropItem);
            if (!remaining.isEmpty()) {
                final Location location = player.getLocation();
                final World world = player.getWorld();
                for (final ItemStack remainingItem : remaining.values()) {
                    world.dropItemNaturally(location, remainingItem, i -> i.setOwner(player.getUniqueId()));
                }
            }

            return;
        }

        // Handle command drop
        if (drop.getCommandDrop() != null) {
            // Format command, replace placeholder
            final String formatCommand = EasterEggDrop.formatCommand(drop.getCommandDrop(), player);

            // Run command as console
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), formatCommand);
        }
    }
}
