package dev.lyphium.egghunt.command;

import com.google.common.collect.Range;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.lyphium.egghunt.data.CommandEasterEggDrop;
import dev.lyphium.egghunt.data.EasterEggDrop;
import dev.lyphium.egghunt.data.ItemEasterEggDrop;
import dev.lyphium.egghunt.inventory.DropsInventory;
import dev.lyphium.egghunt.manager.EggManager;
import dev.lyphium.egghunt.manager.ResourceManager;
import dev.lyphium.egghunt.util.PermissionConstants;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.range.IntegerRangeProvider;
import lombok.Getter;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class EggHuntDropsCommand implements SubCommand {

    @Getter
    private final String name = "drops";

    @Getter
    private final String minimumPermission = PermissionConstants.CONFIGURE;

    @Getter
    private final Component description = Component.translatable("egghunt.command.egghunt.drops.description");

    private final ResourceManager resourceManager;
    private final EggManager eggManager;

    public EggHuntDropsCommand(ResourceManager resourceManager, EggManager eggManager) {
        this.resourceManager = resourceManager;
        this.eggManager = eggManager;
    }

    public LiteralCommandNode<CommandSourceStack> construct() {
        return Commands.literal(name)
                .requires(s -> s.getSender().hasPermission(minimumPermission))
                .executes(this::handleInventory)
                .then(Commands.literal("add")
                        .then(Commands.literal("item")
                                .then(Commands.argument("amount", ArgumentTypes.integerRange())
                                        .then(Commands.argument("weight", IntegerArgumentType.integer(1))
                                                .executes(this::handleItem)
                                                .then(Commands.argument("item", ArgumentTypes.itemStack())
                                                        .executes(this::handleInlineItem))
                                        )
                                )
                        )
                        .then(Commands.literal("command")
                                .then(Commands.argument("weight", IntegerArgumentType.integer(1))
                                        .then(Commands.argument("command", StringArgumentType.greedyString())
                                                .executes(this::handleCommand)
                                        )
                                )
                        )
                )
                .build();
    }

    private int handleInventory(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        final Player player = ctx.getSource().getPlayerOrThrow();

        player.openInventory(new DropsInventory(resourceManager, id -> eggManager.getDropCount().getOrDefault(id, 0), player.locale()).getInventory());
        return 1;
    }

    private int handleItem(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        final Player player = ctx.getSource().getPlayerOrThrow();

        final Range<Integer> amount = ctx.getArgument("amount", IntegerRangeProvider.class).range();
        final int weight = IntegerArgumentType.getInteger(ctx, "weight");

        if (!amount.hasLowerBound() || !amount.hasUpperBound() || amount.lowerEndpoint() < 1) {
            player.sendMessage(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.drops.invalid_range")));
            return 0;
        }

        // Check if item in hand is valid
        final ItemStack item = player.getInventory().getItemInMainHand().asOne();
        if (item.isEmpty()) {
            player.sendMessage(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.drops.invalid_item")));
            return 0;
        }

        final EasterEggDrop drop = new ItemEasterEggDrop(item, amount.lowerEndpoint(), amount.upperEndpoint(), weight);
        resourceManager.addDrop(drop);

        player.sendMessage(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.drops.success")));
        return 1;
    }

    private int handleInlineItem(CommandContext<CommandSourceStack> ctx) {
        final Range<Integer> amount = ctx.getArgument("amount", IntegerRangeProvider.class).range();
        final int weight = IntegerArgumentType.getInteger(ctx, "weight");

        if (!amount.hasLowerBound() || !amount.hasUpperBound() || amount.lowerEndpoint() < 1) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.drops.invalid_range")));
            return 0;
        }

        final ItemStack item = ctx.getArgument("item", ItemStack.class);
        if (item.isEmpty()) {
            ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.drops.invalid_item")));
            return 0;
        }

        final EasterEggDrop drop = new ItemEasterEggDrop(item, amount.lowerEndpoint(), amount.upperEndpoint(), weight);
        resourceManager.addDrop(drop);

        ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.drops.success")));
        return 1;
    }

    private int handleCommand(CommandContext<CommandSourceStack> ctx) {
        final int weight = IntegerArgumentType.getInteger(ctx, "weight");
        final String command = StringArgumentType.getString(ctx, "command");

        final EasterEggDrop drop = new CommandEasterEggDrop(command, weight);
        resourceManager.addDrop(drop);

        ctx.getSource().sendReply(Component.translatable("egghunt.chat.prefix").append(Component.translatable("egghunt.command.egghunt.drops.success")));
        return 1;
    }
}
