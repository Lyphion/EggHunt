package dev.lyphium.egghunt.command;

import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;

import javax.annotation.Nullable;

public interface SubCommand {

    /// Get the name of the sub command.
    ///
    /// @return Name of the command.
    String getName();

    /// Minimum required permission to run the command. Or `null` if no permission is needed.
    ///
    /// @return Minimum permission to run the command.
    /// @implNote Default value is `null`.
    default @Nullable String getMinimumPermission() {
        return null;
    }

    /// Get the description of the sub command.
    ///
    /// @return Description of the command.
    Component getDescription();

    /// Construct the command.
    ///
    /// @return Constructed command.
    LiteralCommandNode<CommandSourceStack> construct();

}
