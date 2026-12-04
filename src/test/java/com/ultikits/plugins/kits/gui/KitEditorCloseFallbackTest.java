package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.UiService;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.event.HandlerList;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiKits.class)
class KitEditorCloseFallbackTest {
    @Autowired
    private KitService kits;
    @Autowired
    private UiService ui;
    @Autowired
    private Scheduler scheduler;
    @Autowired
    private Messages messages;
    @Autowired
    private EditorInventoryGuard guard;

    @Test
    void closeWithoutGuardDoesNotReclaimPlayersOwnStackAfterUnchangedEnd(ServerMock server) {
        var player = server.addPlayer();
        var time = new TestTime(server);
        var kit = new KitDefinition();
        kit.setName("unchanged-fixture");
        var emeralds = new ItemStack(Material.EMERALD, 8);
        var apples = new ItemStack(Material.GOLDEN_APPLE, 2);
        kit.setItems(kits.serializeItems(new ItemStack[]{emeralds}));
        player.getInventory().setItem(0, emeralds.clone());
        var session = new KitEditorGui(ui, scheduler, messages, player, kits, kit, guard).open();
        time.advanceTicks(1);
        var view = player.getOpenInventory();
        view.setCursor(apples.clone());
        server.getPluginManager().callEvent(new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER,
                1, ClickType.LEFT, InventoryAction.PLACE_ALL));
        assertThat(view.getItem(1)).isEqualTo(apples);
        server.getPluginManager().callEvent(new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER,
                1, ClickType.LEFT, InventoryAction.PICKUP_ALL));
        assertThat(view.getCursor()).isEqualTo(apples);
        assertThat(view.getItem(0)).isEqualTo(emeralds);

        HandlerList.unregisterAll(guard);
        player.closeInventory();
        time.advanceTicks(5);

        assertThat(session.isOpen()).isFalse();
        assertThat(player.getInventory().getItem(0)).isEqualTo(emeralds);
        assertThat(Arrays.stream(player.getInventory().getContents())
                .filter(item -> item != null && item.getType() == Material.GOLDEN_APPLE).toList())
                .as("fallback settlement must not refund apples already taken from the editor")
                .isEmpty();
        assertThat(player.getWorld().getEntitiesByClass(Item.class)).isEmpty();
    }
}
