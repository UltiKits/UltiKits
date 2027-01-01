package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.GridSlot;
import com.ultikits.ultitools.ui.UiService;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@UltiToolsTest(UltiKits.class)
class KitEditorGuiTest {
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

    @ConfigureTestBeans
    static void saveOutcomes(BeanOverrides beans) {
        beans.replace(UltiKits.class, KitService.class, mock(KitService.class));
    }

    @BeforeEach
    void resetOutcomes() {
        reset(kits);
    }

    @ParameterizedTest
    @CsvSource({
            "NUMBER_KEY,HOTBAR_SWAP", "SHIFT_LEFT,MOVE_TO_OTHER_INVENTORY",
            "SHIFT_RIGHT,MOVE_TO_OTHER_INVENTORY", "DROP,DROP_ONE_SLOT",
            "CONTROL_DROP,DROP_ALL_SLOT", "SWAP_OFFHAND,HOTBAR_SWAP",
            "MIDDLE,CLONE_STACK", "DOUBLE_CLICK,COLLECT_TO_CURSOR"
    })
    void shortcutsLeaveBothButtonsIdle(ClickType type, InventoryAction action, ServerMock server) {
        var kit = fixture();
        var loan = new ItemStack(Material.EMERALD, 8);
        when(kits.readItems(any())).thenReturn(new ItemStack[]{loan});
        when(kits.saveKitItems(eq(kit.getName()), any(ItemStack[].class), isNull()))
                .thenReturn(KitService.SaveResult.SUCCESS);
        var player = server.addPlayer();
        var time = new TestTime(server);
        var session = new KitEditorGui(ui, scheduler, messages, player, kits, kit, guard).open();
        time.advanceTicks(1);
        var view = player.getOpenInventory();
        click(server, player, 0, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        var inventory = Arrays.stream(player.getInventory().getContents())
                .map(item -> item == null ? null : item.clone()).toArray(ItemStack[]::new);
        assertThat(inventory).contains(loan);
        for (int slot : new int[]{53, 45}) {
            var event = new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER,
                    slot, type, action, type == ClickType.NUMBER_KEY ? 0 : -1);
            server.getPluginManager().callEvent(event);
            time.advanceTicks(3);
            assertThat(event.isCancelled()).isTrue();
            verify(kits, never()).saveKitItems(eq(kit.getName()), any(ItemStack[].class), isNull());
            assertThat(session.isOpen()).isTrue();
            assertThat(view.getItem(0).isEmpty()).isTrue();
            assertThat(player.getInventory().getContents()).containsExactly(inventory);
        }
        click(server, player, 53, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(3);
        verify(kits).saveKitItems(eq(kit.getName()), any(ItemStack[].class), isNull());
        assertThat(session.isOpen()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(KitService.SaveResult.class)
    void savingSettlesExactStacksClosesAndRepliesOnce(KitService.SaveResult result, ServerMock server) {
        var kit = fixture();
        var loan = new ItemStack(Material.EMERALD, 8);
        var contribution = new ItemStack(Material.GOLDEN_APPLE, 2);
        var tail = new ItemStack(Material.DIAMOND, 3);
        var original = new ItemStack[45];
        original[0] = loan;
        original[3] = new ItemStack(Material.AIR);
        original[44] = tail;
        when(kits.readItems(any())).thenReturn(original);
        when(kits.saveKitItems(eq(kit.getName()), any(ItemStack[].class), isNull())).thenReturn(result);
        when(kits.conflictingFiles(kit.getName())).thenReturn(List.of("VIP.yml", "vip.yml"));
        var player = server.addPlayer();
        var time = new TestTime(server);
        var session = new KitEditorGui(ui, scheduler, messages, player, kits, kit, guard).open();
        time.advanceTicks(1);
        var view = player.getOpenInventory();
        assertThat(view.getItem(0)).isEqualTo(loan);
        assertThat(view.getItem(3)).isNull();
        assertThat(view.getItem(44)).isEqualTo(tail);
        assertThat(view.getItem(53).getType()).isEqualTo(Material.EMERALD);
        player.getInventory().setItem(9, contribution.clone());
        click(server, player, 0, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        click(server, player, 54, ClickType.SHIFT_RIGHT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        assertThat(Arrays.asList(player.getInventory().getContents())).contains(loan);
        assertThat(view.getItem(0)).isEqualTo(contribution);
        click(server, player, 53, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);

        verify(kits).saveKitItems(eq(kit.getName()), org.mockito.AdditionalMatchers.aryEq(new ItemStack[]{contribution, tail}), isNull());
        assertThat(session.isOpen()).isFalse();
        var expected = switch (result) {
            case SUCCESS -> "kits.editor.saved";
            case SYSTEM_DISABLED -> "kits.disabled";
            case FILE_CONFLICT -> "kits.conflict.not_changed";
            case FILE_CHANGED_ON_DISK -> "kits.editor.save_file_changed";
            case REFUSED -> "kits.editor.save_refused";
            case FAILED -> "kits.editor.save_error";
        };
        var assertion = new MessageAssertions(messages);
        Arg name = Arg.string("kit", kit.getName());
        switch (result) {
            case FAILED, SYSTEM_DISABLED -> assertion.assertMessage(player, messages.key(expected));
            case FILE_CONFLICT -> assertion.assertMessage(player, messages.key(expected), name,
                    Arg.string("files", "VIP.yml, vip.yml"));
            default -> assertion.assertMessage(player, messages.key(expected), name);
        }
        assertThat(player.nextComponentMessage()).isNull();
        var after = Arrays.stream(player.getInventory().getContents()).filter(stack -> stack != null && !stack.isEmpty()).toList();
        if (result == KitService.SaveResult.SUCCESS) {
            assertThat(after).containsExactly(loan);
        } else {
            assertThat(player.getItemOnCursor().isEmpty()).isTrue();
            assertThat(after).containsExactly(contribution);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void editorForAnEmptyKitStillShowsTheFullControlRow(boolean hasBlob, ServerMock server) {
        var kit = fixture();
        kit.setItems(hasBlob ? "prefilled" : "");
        when(kits.readItems(any())).thenReturn(new ItemStack[0]);
        kit.setDescription(List.of());
        var player = server.addPlayer();
        var time = new TestTime(server);
        var session = new KitEditorGui(ui, scheduler, messages, player, kits, kit, guard).open();
        time.advanceTicks(1);
        var view = player.getOpenInventory();
        assertThat(view.getTopInventory().getSize()).isEqualTo(54);
        var title = messages.render(session.current().title(), player);
        assertThat(title.color().value()).isEqualTo(0x243651);
        assertThat(PlainTextComponentSerializer.plainText().serialize(title)).isEqualTo("Test kit");
        assertThat(session.current().bindings()).hasSize(45);
        for (int slot = 0; slot < 45; slot++) {
            assertThat(view.getItem(slot)).isNull();
        }
        for (int slot = 45; slot <= 53; slot++) {
            Material expected = switch (slot) {
                case 53 -> Material.EMERALD;
                case 49 -> Material.BOOK;
                case 45 -> Material.BARRIER;
                default -> Material.GRAY_STAINED_GLASS_PANE;
            };
            assertThat(view.getItem(slot).getType()).isEqualTo(expected);
        }
        var book = session.current().item(GridSlot.ofIndex(49)).orElseThrow().icon();
        assertThat(book.lore()).singleElement().satisfies(line -> assertThat(PlainTextComponentSerializer.plainText()
                .serialize(messages.render(line, player))).isEqualTo("Test kit"));
        click(server, player, 45, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);
        assertThat(session.isOpen()).isFalse();
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void cancellingARearrangementAndPartialWithdrawalLeavesOriginalStackAndFileUntouched(ServerMock server) {
        var kit = fixture();
        var original = new ItemStack(Material.EMERALD, 8);
        when(kits.readItems(any())).thenReturn(new ItemStack[]{original});
        var player = server.addPlayer();
        player.getInventory().setItem(0, new ItemStack(Material.EMERALD, 2));
        var time = new TestTime(server);
        var session = new KitEditorGui(ui, scheduler, messages, player, kits, kit, guard).open();
        time.advanceTicks(1);
        click(server, player, 0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        click(server, player, 4, ClickType.LEFT, InventoryAction.PLACE_ALL);
        click(server, player, 4, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        assertThat(player.getOpenInventory().getItem(4)).isEqualTo(new ItemStack(Material.EMERALD, 4));
        assertThat(player.getItemOnCursor()).isEqualTo(new ItemStack(Material.EMERALD, 4));
        click(server, player, 45, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);

        assertThat(session.isOpen()).isFalse();
        assertThat(player.getItemOnCursor().isEmpty()).isTrue();
        assertThat(player.getInventory().getItem(0)).isEqualTo(new ItemStack(Material.EMERALD, 2));
        assertThat(original.getAmount()).isEqualTo(8);
        assertThat(kit.getItems()).isEqualTo("prefilled");
        verify(kits, never()).saveKitItems(any(), any(), any());
    }

    @Test
    void loadingFortyFiveStacksNeverOverwritesTheButtons(ServerMock server) {
        var kit = fixture();
        var prefill = new ItemStack[45];
        Arrays.fill(prefill, new ItemStack(Material.GOLDEN_APPLE));
        when(kits.readItems(any())).thenReturn(prefill);
        var player = server.addPlayer();
        new KitEditorGui(ui, scheduler, messages, player, kits, kit, guard).open();
        new TestTime(server).advanceTicks(1);
        assertThat(player.getOpenInventory().getItem(44)).isEqualTo(prefill[44]);
        assertThat(player.getOpenInventory().getItem(53).getType()).isEqualTo(Material.EMERALD);
        assertThat(player.getOpenInventory().getItem(45).getType()).isEqualTo(Material.BARRIER);
    }

    @ParameterizedTest
    @ValueSource(strings = {"W", "界"})
    void longNamesFitTheHeaderAndKeepTheirFullColorAndTextInTheBook(String glyph, ServerMock server) {
        var kit = fixture();
        kit.setItems("");
        var name = glyph.repeat(40);
        kit.setDisplayName("&b" + name);
        var player = server.addPlayer();
        var session = new KitEditorGui(ui, scheduler, messages, player, kits, kit, guard).open();
        new TestTime(server).advanceTicks(1);
        var plain = PlainTextComponentSerializer.plainText();
        var title = plain.serialize(messages.render(session.current().title(), player));
        assertThat(title).startsWith(glyph).endsWith("...");
        assertThat((title.length() - 3) * (glyph.equals("W") ? 7 : 10) + 9).isLessThanOrEqualTo(160);
        var book = session.current().item(GridSlot.ofIndex(49)).orElseThrow().icon();
        var full = messages.render(book.lore().getFirst(), player);
        assertThat(plain.serialize(full)).isEqualTo(name);
        assertThat(full.color().value()).isEqualTo(0x55FFFF);
        assertThat(kit.getDisplayName()).isEqualTo("&b" + name);
    }

    private static KitDefinition fixture() {
        var kit = new KitDefinition();
        kit.setName("editor-test");
        kit.setDisplayName("&aTest kit");
        kit.setItems("prefilled");
        return kit;
    }

    private static void click(ServerMock server, PlayerMock player, int slot, ClickType type, InventoryAction action) {
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, slot, type, action));
    }
}
