package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.DropRecordingWorld;
import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.UiService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Item;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiKits.class)
class KitEditorGestureTest {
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

    @ParameterizedTest
    @CsvSource({"LEFT,PICKUP_ALL,PLACE_ALL,8,8", "RIGHT,PICKUP_HALF,PLACE_ONE,4,1"})
    void cursorPickupAndPlaceUseRealItems(ClickType click, InventoryAction pickup, InventoryAction place,
                                         int taken, int deposited, ServerMock server) {
        Edit edit = open(server);
        assertThat(edit.click(0, click, pickup).isCancelled()).isTrue();
        assertAmount(edit.view().getItem(0), Material.EMERALD, 8 - taken);
        assertAmount(edit.view().getCursor(), Material.EMERALD, taken);
        assertThat(edit.click(1, click, place).isCancelled()).isTrue();
        assertAmount(edit.view().getItem(1), Material.EMERALD, deposited);
        assertAmount(edit.view().getCursor(), Material.EMERALD, taken - deposited);
        edit.closeAndCheck(0);
    }

    @Test
    void differentStacksSwapOnlyWithLeftClick(ServerMock server) {
        Edit edit = open(server);
        edit.view().setCursor(new ItemStack(Material.GOLDEN_APPLE, 2));
        edit.click(0, ClickType.RIGHT, InventoryAction.SWAP_WITH_CURSOR);
        assertAmount(edit.view().getItem(0), Material.EMERALD, 8);
        assertAmount(edit.view().getCursor(), Material.GOLDEN_APPLE, 2);
        edit.click(0, ClickType.LEFT, InventoryAction.SWAP_WITH_CURSOR);
        assertAmount(edit.view().getItem(0), Material.GOLDEN_APPLE, 2);
        assertAmount(edit.view().getCursor(), Material.EMERALD, 8);
        edit.closeAndCheck(2);
    }

    @ParameterizedTest
    @CsvSource({"SHIFT_LEFT", "SHIFT_RIGHT"})
    void shiftMovesBothWaysAndNeverConsumesControlIcons(ClickType click, ServerMock server) {
        Edit edit = open(server);
        edit.player().getInventory().setItem(9, new ItemStack(Material.GOLDEN_APPLE, 2));
        edit.click(54, click, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        assertAmount(edit.player().getInventory().getItem(9), Material.GOLDEN_APPLE, 0);
        assertAmount(edit.view().getItem(1), Material.GOLDEN_APPLE, 2);
        assertAmount(edit.view().getItem(45), Material.EMERALD, 1);
        edit.click(0, click, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        assertAmount(edit.view().getItem(0), Material.EMERALD, 0);
        assertThat(amount(edit.player(), Material.EMERALD)).isEqualTo(8);
        edit.closeAndCheck(2);
    }

    @ParameterizedTest
    @CsvSource({"HOTBAR_SWAP", "HOTBAR_MOVE_AND_READD"})
    void numberedHotbarSwapMovesRealStacks(InventoryAction action, ServerMock server) {
        Edit edit = open(server);
        edit.player().getInventory().setItem(2, new ItemStack(Material.GOLDEN_APPLE, 2));
        assertThat(edit.click(0, ClickType.NUMBER_KEY, action, 2).isCancelled()).isTrue();
        assertAmount(edit.view().getItem(0), Material.GOLDEN_APPLE, 2);
        assertAmount(edit.player().getInventory().getItem(2), Material.EMERALD, 8);
        edit.closeAndCheck(2);
    }

    @ParameterizedTest
    @CsvSource({
            "0,SWAP_OFFHAND,HOTBAR_SWAP", "0,DOUBLE_CLICK,COLLECT_TO_CURSOR", "54,DOUBLE_CLICK,COLLECT_TO_CURSOR",
            "47,DOUBLE_CLICK,COLLECT_TO_CURSOR", "0,DROP,DROP_ONE_SLOT", "0,CONTROL_DROP,DROP_ALL_SLOT",
            "0,MIDDLE,CLONE_STACK", "54,MIDDLE,CLONE_STACK", "0,CREATIVE,UNKNOWN", "54,CREATIVE,UNKNOWN",
            "0,RIGHT,PICKUP_FROM_BUNDLE", "0,RIGHT,PICKUP_ALL_INTO_BUNDLE", "0,RIGHT,PICKUP_SOME_INTO_BUNDLE",
            "0,RIGHT,PLACE_FROM_BUNDLE", "0,RIGHT,PLACE_ALL_INTO_BUNDLE", "0,RIGHT,PLACE_SOME_INTO_BUNDLE",
            "54,RIGHT,PICKUP_FROM_BUNDLE", "54,RIGHT,PICKUP_ALL_INTO_BUNDLE", "54,RIGHT,PICKUP_SOME_INTO_BUNDLE",
            "54,RIGHT,PLACE_FROM_BUNDLE", "54,RIGHT,PLACE_ALL_INTO_BUNDLE", "54,RIGHT,PLACE_SOME_INTO_BUNDLE",
            "54,NUMBER_KEY,HOTBAR_MOVE_AND_READD", "0,SHIFT_LEFT,NOTHING", "0,NUMBER_KEY,HOTBAR_SWAP",
            "0,NUMBER_KEY,NOTHING", "0,UNKNOWN,UNKNOWN", "-999,UNKNOWN,UNKNOWN", "96,SHIFT_LEFT,MOVE_TO_OTHER_INVENTORY"
    })
    void rejectedClickDoesNotChangeRealQuantities(int slot, ClickType type, InventoryAction action, ServerMock server) {
        Edit edit = open(server);
        Material input = type == ClickType.DOUBLE_CLICK ? Material.EMERALD : Material.GOLDEN_APPLE;
        edit.view().setCursor(new ItemStack(input, 2));
        edit.player().getInventory().setItemInOffHand(new ItemStack(Material.IRON_INGOT, 3));
        edit.player().getInventory().setItem(9, new ItemStack(Material.EMERALD, 1));
        assertThat(edit.click(slot, type, action).isCancelled()).isTrue();
        edit.time().advanceTicks(3);
        assertAmount(edit.view().getItem(0), Material.EMERALD, 8);
        assertAmount(edit.view().getCursor(), input, 2);
        assertAmount(edit.player().getInventory().getItem(9), Material.EMERALD, 1);
        assertAmount(edit.player().getInventory().getItemInOffHand(), Material.IRON_INGOT, 3);
        assertThat(edit.player().getWorld().getEntitiesByClass(Item.class)).isEmpty();
        assertThat(edit.session().isOpen()).isTrue();
        edit.player().closeInventory();
        edit.time().advanceTicks(3);
        assertThat(amount(edit.player(), Material.EMERALD)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"LEFT,PICKUP_ALL", "RIGHT,PICKUP_HALF", "LEFT,PLACE_ALL", "RIGHT,PLACE_ONE",
            "LEFT,SWAP_WITH_CURSOR", "NUMBER_KEY,HOTBAR_SWAP", "SWAP_OFFHAND,HOTBAR_SWAP",
            "DROP,DROP_ONE_SLOT", "CONTROL_DROP,DROP_ALL_SLOT"})
    void lowerInventoryKeepsNativeInputWhenNothingIsOwed(ClickType click, InventoryAction action, ServerMock server) {
        Edit edit = open(server);
        edit.player().getInventory().setItem(9, new ItemStack(Material.IRON_INGOT, 3));
        assertThat(edit.click(54, click, action, 2).isCancelled()).isFalse();
        assertAmount(edit.view().getItem(0), Material.EMERALD, 8);
        edit.closeAndCheck(0);
        assertThat(amount(edit.player(), Material.IRON_INGOT)).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void upperOnlyDragSpendsTheCursorOnTheFollowingTick(boolean single, ServerMock server) {
        Edit edit = open(server);
        edit.view().setCursor(new ItemStack(Material.GOLDEN_APPLE, 8));
        int placed = single ? 1 : 4;
        assertThat(edit.drag(single, 1, 2).isCancelled()).isTrue();
        assertAmount(edit.view().getCursor(), Material.GOLDEN_APPLE, 8);
        edit.time().advanceTicks(3);
        assertAmount(edit.view().getItem(1), Material.GOLDEN_APPLE, placed);
        assertAmount(edit.view().getItem(2), Material.GOLDEN_APPLE, placed);
        assertAmount(edit.view().getCursor(), Material.GOLDEN_APPLE, 8 - placed * 2);
        edit.closeAndCheck(placed * 2);
    }

    @ParameterizedTest
    @CsvSource({"true,1,54,true", "false,1,54,true", "true,1,47,true", "false,1,47,true",
            "true,54,55,false", "false,54,55,false"})
    void dragBoundaryKeepsUneditedSlotsUnchanged(boolean single, int first, int second, boolean cancelled, ServerMock server) {
        Edit edit = open(server);
        edit.view().setCursor(new ItemStack(Material.GOLDEN_APPLE, 8));
        assertThat(edit.drag(single, first, second).isCancelled()).isEqualTo(cancelled);
        edit.time().advanceTicks(3);
        assertAmount(edit.view().getCursor(), Material.GOLDEN_APPLE, 8);
        assertAmount(edit.view().getItem(1), Material.GOLDEN_APPLE, 0);
        assertAmount(edit.view().getItem(47), Material.BLACK_STAINED_GLASS_PANE, 1);
        assertAmount(edit.view().getItem(54), Material.GOLDEN_APPLE, 0);
        edit.closeAndCheck(0);
    }

    @ParameterizedTest
    @CsvSource({"WINDOW_BORDER_LEFT,DROP_ALL_CURSOR,-999", "WINDOW_BORDER_RIGHT,DROP_ONE_CURSOR,-999",
            "CONTROL_DROP,DROP_ALL_SLOT,54", "DROP,DROP_ONE_SLOT,54"})
    void publicGuardCancelsDroppingLoanBeforeVanillaCanRun(ClickType click, InventoryAction action, int slot, ServerMock server) {
        Edit edit = open(server);
        if (slot < 0) {
            edit.click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
            assertAmount(edit.view().getCursor(), Material.EMERALD, 8);
        } else {
            edit.click(0, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
            var inventory = edit.player().getInventory();
            int movedTo = inventory.first(Material.EMERALD);
            ItemStack loan = inventory.getItem(movedTo);
            inventory.setItem(movedTo, null);
            edit.view().setItem(54, loan);
            assertAmount(edit.view().getItem(54), Material.EMERALD, 8);
        }
        InventoryClickEvent event = edit.event(slot, click, action, -1);
        // Called directly: the framework also cancels outside drops, which would hide a missing guard.
        guard.protectClick(event);
        assertThat(event.isCancelled()).isTrue();
        edit.closeAndCheck(0);
    }

    @ParameterizedTest
    @CsvSource({"WINDOW_BORDER_LEFT,DROP_ALL_CURSOR", "WINDOW_BORDER_RIGHT,DROP_ONE_CURSOR"})
    void outsideDropOfUnrelatedPersonalStackStaysOnTheCursor(ClickType click, InventoryAction action, ServerMock server) {
        Edit edit = open(server);
        edit.click(0, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        assertThat(amount(edit.player(), Material.EMERALD)).isEqualTo(8);
        edit.view().setCursor(new ItemStack(Material.IRON_INGOT));

        assertThat(edit.click(-999, click, action).isCancelled()).isTrue();
        assertAmount(edit.view().getCursor(), Material.IRON_INGOT, 1);
        edit.view().setCursor(ItemStack.empty());
        edit.closeAndCheck(0);
    }

    @ParameterizedTest
    @CsvSource({"escape", "cancel", "replacement", "quit"})
    void closingByDifferentRoutesSettlesBeforeChangingInventories(String route, ServerMock server) {
        Edit edit = open(server);
        edit.player().getInventory().setItem(9, new ItemStack(Material.GOLDEN_APPLE, 2));
        edit.click(54, ClickType.SHIFT_RIGHT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        edit.click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        switch (route) {
            case "escape" -> edit.player().closeInventory();
            case "cancel" -> edit.click(53, ClickType.LEFT, InventoryAction.PLACE_ALL);
            case "replacement" -> edit.player().openInventory(Bukkit.createInventory(null, 9));
            case "quit" -> edit.player().disconnect();
            default -> throw new AssertionError(route);
        }
        edit.time().advanceTicks(5);
        edit.assertSettled(2);
    }

    @ParameterizedTest
    @CsvSource({"true", "false"})
    void deathSettlesTheInventoryOrTheVanillaDropListOnce(boolean keepInventory, ServerMock server) {
        Edit edit = open(server);
        var loan = new ItemStack(Material.EMERALD, 8);
        var contribution = new ItemStack(Material.GOLDEN_APPLE, 2);
        edit.view().setCursor(contribution.clone());
        edit.click(0, ClickType.LEFT, InventoryAction.SWAP_WITH_CURSOR);
        edit.view().setItem(54, edit.view().getCursor());
        edit.view().setCursor(ItemStack.empty());
        assertAmount(edit.view().getItem(54), Material.EMERALD, 8);
        assertAmount(edit.view().getItem(0), Material.GOLDEN_APPLE, 2);
        var drops = new ArrayList<ItemStack>();
        if (!keepInventory) {
            drops.add(loan);
        }
        var death = new PlayerDeathEvent(edit.player(), DamageSource.builder(DamageType.GENERIC).build(),
                drops, 0, (net.kyori.adventure.text.Component) null, true);
        death.setKeepInventory(keepInventory);
        server.getPluginManager().callEvent(death);
        if (!keepInventory) {
            edit.player().getInventory().clear();
        }
        edit.player().closeInventory();
        edit.time().advanceTicks(3);
        edit.assertSettled(keepInventory ? 2 : 0);
        assertThat(drops).isEqualTo(keepInventory ? List.of() : List.of(contribution));
    }

    @Test
    void closingWithNoRoomReturnsTheExactContributionAsOneWorldDrop(ServerMock server) {
        Edit edit = open(server);
        var contribution = new ItemStack(Material.GOLDEN_APPLE, 2);
        edit.view().setCursor(contribution.clone());
        edit.click(1, ClickType.LEFT, InventoryAction.PLACE_ALL);
        assertAmount(edit.view().getItem(1), Material.GOLDEN_APPLE, 2);
        for (int slot = 0; slot < edit.player().getInventory().getSize(); slot++) {
            edit.player().getInventory().setItem(slot, new ItemStack(Material.STONE, 64));
        }
        DropRecordingWorld world = DropRecordingWorld.create();
        edit.player().setLocation(new Location(world, 10, 64, 10));

        edit.player().closeInventory();
        edit.time().advanceTicks(5);
        assertThat(edit.session().isOpen()).isFalse();
        assertThat(amount(edit.player(), Material.GOLDEN_APPLE)).isZero();
        assertThat(amount(edit.player(), Material.EMERALD)).isZero();
        assertThat(world.drops()).containsExactly(new DropRecordingWorld.Drop(
                contribution, edit.player().getLocation(), edit.player().getUniqueId(), false));
    }

    private Edit open(ServerMock server) {
        PlayerMock player = server.addPlayer();
        KitDefinition kit = new KitDefinition();
        kit.setName("gesture-fixture");
        kit.setItems(kits.serializeItems(new ItemStack[]{new ItemStack(Material.EMERALD, 8)}));
        GridSession session = new KitEditorGui(ui, scheduler, messages, player, kits, kit, guard).open();
        TestTime time = new TestTime(server);
        time.advanceTicks(1);
        assertAmount(player.getOpenInventory().getItem(0), Material.EMERALD, 8);
        return new Edit(server, player, player.getOpenInventory(), time, session);
    }

    private static long amount(PlayerMock player, Material type) {
        return Arrays.stream(player.getInventory().getContents())
                .filter(stack -> stack != null && stack.getType() == type).mapToLong(ItemStack::getAmount).sum();
    }

    private static void assertAmount(ItemStack stack, Material type, int quantity) {
        if (quantity == 0) {
            assertThat(stack == null || stack.isEmpty()).isTrue();
        } else {
            assertThat(stack).isEqualTo(new ItemStack(type, quantity));
        }
    }

    private record Edit(ServerMock server, PlayerMock player, InventoryView view, TestTime time, GridSession session) {
        InventoryClickEvent click(int raw, ClickType type, InventoryAction action) {
            return click(raw, type, action, -1);
        }

        InventoryClickEvent click(int raw, ClickType type, InventoryAction action, int hotbar) {
            InventoryClickEvent event = event(raw, type, action, hotbar);
            server.getPluginManager().callEvent(event);
            return event;
        }

        InventoryClickEvent event(int raw, ClickType type, InventoryAction action, int hotbar) {
            return new InventoryClickEvent(view,
                    raw < 0 ? InventoryType.SlotType.OUTSIDE : InventoryType.SlotType.CONTAINER, raw, type, action, hotbar);
        }

        InventoryDragEvent drag(boolean single, int first, int second) {
            int placed = single ? 1 : 4;
            ItemStack cursor = single ? new ItemStack(Material.GOLDEN_APPLE, 6) : ItemStack.empty();
            Map<Integer, ItemStack> targets = new LinkedHashMap<>();
            for (int raw : new int[]{first, second}) {
                targets.put(raw, new ItemStack(Material.GOLDEN_APPLE, placed));
            }
            InventoryDragEvent event = new InventoryDragEvent(view, cursor, view.getCursor(), single, targets);
            server.getPluginManager().callEvent(event);
            return event;
        }

        void closeAndCheck(int apples) {
            player.closeInventory();
            time.advanceTicks(3);
            assertSettled(apples);
        }

        void assertSettled(int apples) {
            assertThat(session.isOpen()).isFalse();
            assertThat(amount(player, Material.EMERALD)).isZero();
            assertThat(amount(player, Material.GOLDEN_APPLE)).isEqualTo(apples);
            assertThat(player.getWorld().getEntitiesByClass(Item.class)).isEmpty();
        }
    }
}
