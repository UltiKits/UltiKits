package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.DropRecordingWorld;
import com.ultikits.plugins.kits.MockBukkitSupport;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EditorCustodyTest {
    private PlayerMock player;
    private InventoryView view;
    private EditorInventoryGuard guard;

    @BeforeEach
    void start() {
        MockBukkitSupport.bootstrap();
        player = MockBukkit.getMock().addPlayer();
        view = player.openInventory(Bukkit.createInventory(null, 54));
        guard = new EditorInventoryGuard();
    }

    @AfterEach
    void stop() {
        MockBukkitSupport.shutdown();
    }

    @Test
    void refusingLowerDropPreventsAWorldCopyWhenTheKitIsUnchanged() {
        var baseline = List.of(new ItemStack(Material.EMERALD, 3));
        guard.track(view, new EditorCustody(baseline, List::of));
        view.setItem(54, baseline.getFirst().clone());

        InventoryClickEvent drop = click(54, ClickType.CONTROL_DROP, InventoryAction.DROP_ALL_SLOT);
        guard.protectClick(drop);
        if (!drop.isCancelled()) {
            player.getWorld().dropItem(player.getLocation(), view.getItem(54));
            view.setItem(54, null);
        }
        guard.settleClose(new InventoryCloseEvent(view));

        assertThat(drop.isCancelled()).isTrue();
        assertThat(player.getInventory().contains(Material.EMERALD)).isFalse();
        assertThat(player.getWorld().getEntitiesByClass(Item.class)).isEmpty();
        assertThat(baseline.getFirst().getAmount()).isEqualTo(3);
    }

    @Test
    void outsideDropNeverEscapesAndCursorLoanIsReclaimedOnClose() {
        var baseline = List.of(new ItemStack(Material.EMERALD, 3));
        guard.track(view, new EditorCustody(baseline, List::of));
        view.setCursor(baseline.getFirst().clone());

        for (var action : List.of(InventoryAction.DROP_ALL_CURSOR, InventoryAction.DROP_ONE_CURSOR)) {
            InventoryClickEvent drop = click(InventoryView.OUTSIDE, ClickType.LEFT, action);
            guard.protectClick(drop);
            assertThat(drop.isCancelled()).isTrue();
            assertThat(view.getCursor()).isEqualTo(baseline.getFirst());
        }
        guard.settleClose(new InventoryCloseEvent(view));
        assertThat(view.getCursor().isEmpty()).isTrue();
    }

    @Test
    void canDropPersonallyOwnedItemsIncludingSurplusOfTheBorrowedType() {
        guard.track(view, new EditorCustody(List.of(new ItemStack(Material.EMERALD, 3)), List::of));
        view.setItem(54, new ItemStack(Material.EMERALD, 4));
        view.setItem(55, new ItemStack(Material.APPLE));

        InventoryClickEvent single = click(54, ClickType.DROP, InventoryAction.DROP_ONE_SLOT);
        guard.protectClick(single);
        assertThat(single.isCancelled()).isFalse();
        InventoryClickEvent personal = click(55, ClickType.CONTROL_DROP, InventoryAction.DROP_ALL_SLOT);
        guard.protectClick(personal);
        assertThat(personal.isCancelled()).isFalse();
        personal.setCancelled(true);
        guard.protectClick(personal);
        assertThat(personal.isCancelled()).isTrue();
    }

    @Test
    void cancelsOnceAndReclaimsBeforeReturningToAFilledInventory() {
        var personal = new ItemStack(Material.GOLDEN_APPLE, 2);
        var baseline = List.of(new ItemStack(Material.EMERALD, 3));
        guard.track(view, new EditorCustody(baseline, () -> List.of(personal)));
        for (int slot = 0; slot < player.getInventory().getStorageContents().length; slot++) {
            player.getInventory().setItem(slot, new ItemStack(Material.STONE, 64));
        }
        player.getInventory().setItem(0, baseline.getFirst().clone());

        guard.settleClose(new InventoryCloseEvent(view));
        guard.settleClose(new InventoryCloseEvent(view));

        assertThat(player.getInventory().getItem(0)).isEqualTo(personal);
        assertThat(player.getWorld().getEntitiesByClass(Item.class)).isEmpty();
        assertThat(player.getInventory().contains(Material.EMERALD)).isFalse();
    }

    @Test
    void deathDropSettlementRemovesLoansButKeepsPersonalItems() {
        var baseline = List.of(new ItemStack(Material.EMERALD, 3));
        var deposit = new ItemStack(Material.GOLDEN_APPLE, 2);
        var custody = new EditorCustody(baseline, () -> List.of(deposit));
        var ownSword = new ItemStack(Material.IRON_SWORD);
        var drops = new ArrayList<>(List.of(ownSword, new ItemStack(Material.EMERALD, 4)));

        custody.cancel(view, drops);

        assertThat(drops).containsExactly(ownSword, new ItemStack(Material.EMERALD), deposit);
    }

    @Test
    void whatDoesNotFitOnCancelIsDroppedOnceForTheEditorOnly() {
        DropRecordingWorld world = enterRecordingWorld();
        // MockBukkit's addItem also uses the armour and off-hand slots, so fill those too.
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            player.getInventory().setItem(slot, new ItemStack(Material.STONE, 64));
        }
        player.getInventory().setItem(0, new ItemStack(Material.GOLDEN_APPLE, 62));
        guard.track(view, new EditorCustody(List.of(), () -> List.of(new ItemStack(Material.GOLDEN_APPLE, 5))));

        guard.settleClose(new InventoryCloseEvent(view));
        guard.settleClose(new InventoryCloseEvent(view));

        assertThat(player.getInventory().getItem(0)).isEqualTo(new ItemStack(Material.GOLDEN_APPLE, 64));
        assertThat(world.drops()).containsExactly(new DropRecordingWorld.Drop(
                new ItemStack(Material.GOLDEN_APPLE, 3), player.getLocation(), player.getUniqueId(), false));
    }

    @Test
    void onDeathTheEditorsItemsJoinTheOrdinaryDeathDrops() {
        DropRecordingWorld world = enterRecordingWorld();
        var deposit = new ItemStack(Material.GOLDEN_APPLE, 5);
        guard.track(view, new EditorCustody(List.of(), () -> List.of(deposit)));
        var deathDrops = new ArrayList<ItemStack>();
        PlayerDeathEvent death = mock(PlayerDeathEvent.class);
        when(death.getEntity()).thenReturn(player);
        when(death.getDrops()).thenReturn(deathDrops);

        guard.settleDeath(death);

        assertThat(deathDrops).containsExactly(deposit);
        assertThat(world.drops()).isEmpty();
    }

    private DropRecordingWorld enterRecordingWorld() {
        DropRecordingWorld world = DropRecordingWorld.create();
        player.setLocation(new Location(world, 10, 64, 10));
        return world;
    }

    private InventoryClickEvent click(int rawSlot, ClickType type, InventoryAction action) {
        return new InventoryClickEvent(view, rawSlot < 0 ? InventoryType.SlotType.OUTSIDE : InventoryType.SlotType.CONTAINER,
                rawSlot, type, action);
    }
}
