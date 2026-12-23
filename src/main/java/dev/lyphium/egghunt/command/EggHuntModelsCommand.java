package dev.lyphium.egghunt.command;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.lyphium.egghunt.inventory.EasterEggInventory;
import dev.lyphium.egghunt.manager.ResourceManager;
import dev.lyphium.egghunt.util.PermissionConstants;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import lombok.Getter;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

public final class EggHuntModelsCommand implements SubCommand {

    @Getter
    private final String name = "models";

    @Getter
    private final String minimumPermission = PermissionConstants.CONFIGURE;

    @Getter
    private final Component description = Component.translatable("egghunt.command.egghunt.models.description");

    private final ResourceManager resourceManager;

    public EggHuntModelsCommand(ResourceManager resourceManager) {
        this.resourceManager = resourceManager;
    }

    public LiteralCommandNode<CommandSourceStack> construct() {
        return Commands.literal(name)
                .requires(s -> s.getSender().hasPermission(minimumPermission))
                .executes(this::handle)
                .build();
    }

    private int handle(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        final Player player = ctx.getSource().getPlayerOrThrow();

        player.openInventory(new EasterEggInventory(resourceManager, player.locale()).getInventory());
        return 1;
    }
}
