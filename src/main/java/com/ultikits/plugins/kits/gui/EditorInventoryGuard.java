package com.ultikits.plugins.kits.gui;

import com.ultikits.ultitools.annotations.EventListener;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@EventListener
public class EditorInventoryGuard implements Listener {
    private final Map<UUID, Edit> pending = new HashMap<>();

    void track(InventoryView view, EditorCustody custody) {
        pending.put(view.getPlayer().getUniqueId(), new Edit(view, custody));
    }

    void forget(UUID viewer, EditorCustody custody) {
        pending.computeIfPresent(viewer, (id, edit) -> edit.custody() == custody ? null : edit);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void protectClick(InventoryClickEvent event) {
        InventoryView view = event.getView();
        Edit edit = lookup(view);
        if (edit == null) {
            return;
        }
        switch (event.getAction()) {
            case DROP_ALL_CURSOR, DROP_ONE_CURSOR -> {
                ItemStack item = view.getCursor();
                if (item != null && !edit.custody().canRelease(view, item,
                        event.getAction() == InventoryAction.DROP_ONE_CURSOR ? 1 : item.getAmount())) {
                    event.setCancelled(true);
                }
            }
            case DROP_ALL_SLOT, DROP_ONE_SLOT -> {
                ItemStack item = event.getCurrentItem();
                if (item != null && !edit.custody().canRelease(view, item,
                        event.getAction() == InventoryAction.DROP_ONE_SLOT ? 1 : item.getAmount())) {
                    event.setCancelled(true);
                }
            }
            default -> {
                // Defensive: Paper's native creative packets use the player's inventory view, not this editor.
                if (event instanceof InventoryCreativeEvent creative && event.getRawSlot() >= view.getTopInventory().getSize()) {
                    ItemStack previous = event.getCurrentItem();
                    ItemStack replacement = creative.getCursor();
                    if (previous != null) {
                        int retained = replacement != null && replacement.isSimilar(previous) ? replacement.getAmount() : 0;
                        if (!edit.custody().canRelease(view, previous, Math.max(0, previous.getAmount() - retained))) {
                            event.setCancelled(true);
                        }
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void protectDrop(PlayerDropItemEvent event) {
        InventoryView view = event.getPlayer().getOpenInventory();
        Edit edit = lookup(view);
        if (edit != null && !edit.custody().canRelease(view, event.getItemDrop().getItemStack(), 0)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void settleClose(InventoryCloseEvent event) {
        settle(event.getView());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void settleQuit(PlayerQuitEvent event) {
        settle(event.getPlayer().getOpenInventory());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void settleDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        InventoryView view = player.getOpenInventory();
        Edit edit = lookup(view);
        if (edit != null) {
            forget(player.getUniqueId(), edit.custody());
            edit.custody().cancel(view, event.getKeepInventory() ? null : event.getDrops());
        }
    }

    private void settle(InventoryView view) {
        Edit edit = lookup(view);
        if (edit != null) {
            forget(view.getPlayer().getUniqueId(), edit.custody());
            edit.custody().cancel(view);
        }
    }

    private Edit lookup(InventoryView view) {
        Edit edit = pending.get(view.getPlayer().getUniqueId());
        return edit != null && edit.view().getTopInventory().equals(view.getTopInventory()) ? edit : null;
    }

    private record Edit(InventoryView view, EditorCustody custody) { }
}
