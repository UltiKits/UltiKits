package com.ultikits.plugins.kits.service;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/** Puts items that did not fit in a player's inventory on the ground, reserved for that player. */
public final class OwnedDrops {

    private OwnedDrops() {
    }

    /**
     * Drops the stack at the player's location. Only that player can pick it up, and mobs cannot. Both are set before
     * the item enters the world. The server saves the owner with the item, but not the setting for mobs. A hopper can
     * still collect the item.
     * <p>
     * 把物品掉落在玩家脚下，只有该玩家能捡起，生物不能捡起；物品进入世界之前就已设好。物主会随物品存盘，
     * 生物的设置不会。漏斗仍可收走。
     */
    public static void drop(Player player, ItemStack stack) {
        UUID owner = player.getUniqueId();
        player.getWorld().dropItemNaturally(player.getLocation(), stack, item -> {
            item.setOwner(owner);
            item.setCanMobPickup(false);
        });
    }
}
