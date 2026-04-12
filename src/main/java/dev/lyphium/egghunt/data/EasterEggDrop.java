package dev.lyphium.egghunt.data;

import java.util.UUID;

/**
 * Easter egg drop .
 */
public sealed interface EasterEggDrop
        permits ItemEasterEggDrop, CommandEasterEggDrop {

    /**
     * ID of the drop.
     */
    UUID id();

    /**
     * Weight of this drop, compared to others.
     */
    int weight();
}
