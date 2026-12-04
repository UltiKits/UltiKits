package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.CloseReason;
import com.ultikits.ultitools.ui.UiResult;
import com.ultikits.ultitools.ui.UiService;
import org.bukkit.Material;
import org.bukkit.entity.Item;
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
class KitEditorUnloadTest {
    @Autowired
    private UltiKits plugin;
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
    void ownerUnloadReturnsTheContributionAndReclaimsThePrefillExactlyOnce(ServerMock server) {
        var player = server.addPlayer();
        var time = new TestTime(server);
        var kit = new KitDefinition();
        kit.setName("unload-fixture");
        var prefill = new ItemStack(Material.EMERALD, 8);
        var contribution = new ItemStack(Material.GOLDEN_APPLE, 2);
        kit.setItems(kits.serializeItems(new ItemStack[]{prefill}));
        var session = new KitEditorGui(ui, scheduler, messages, player, kits, kit, guard).open();
        time.advanceTicks(1);
        var view = player.getOpenInventory();
        view.setCursor(contribution.clone());
        server.getPluginManager().callEvent(new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER,
                0, ClickType.LEFT, InventoryAction.SWAP_WITH_CURSOR));
        assertThat(view.getCursor()).isEqualTo(prefill);
        assertThat(view.getItem(0)).isEqualTo(contribution);
        assertThat(player.getInventory().contains(Material.GOLDEN_APPLE)).isFalse();

        UltiKits.getPluginManager().unregister(plugin);
        time.advanceTicks(5);
        assertThat(session.result().toCompletableFuture().join()).isEqualTo(new UiResult.Closed<>(CloseReason.OWNER_UNLOADED));
        assertThat(player.getItemOnCursor().isEmpty()).isTrue();
        assertThat(Arrays.stream(player.getInventory().getContents())
                .filter(item -> item != null && !item.isEmpty()).toList()).containsExactly(contribution);
        assertThat(player.getWorld().getEntitiesByClass(Item.class)).isEmpty();
    }
}
