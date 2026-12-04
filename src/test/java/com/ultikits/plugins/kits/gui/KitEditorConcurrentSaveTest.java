package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.UiService;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiKits.class)
class KitEditorConcurrentSaveTest {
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
    void staleEditorCannotSaveASecondWithdrawalOfTheSamePrefill(ServerMock server) throws IOException {
        var first = server.addPlayer();
        var second = server.addPlayer();
        var time = new TestTime(server);
        var folder = Path.of(plugin.getResourceFolderPath(), "kits");
        Files.createDirectories(folder);
        Path fixture = folder.resolve("custody-concurrent.yml");
        Files.writeString(fixture, "displayName: Concurrent custody\n");
        kits.loadKits();
        var kit = kits.getKit("custody-concurrent");
        assertThat(kit).isNotNull();
        assertThat(kits.saveKitItems(kit.getName(), new ItemStack[]{new ItemStack(Material.EMERALD, 3)}))
                .isEqualTo(KitService.SaveResult.SUCCESS);
        assertThat(kits.deserializeItems(kit.getItems())).containsExactly(new ItemStack(Material.EMERALD, 3));

        var firstScreen = new KitEditorGui(ui, scheduler, messages, first, kits, kit, guard).open();
        var secondScreen = new KitEditorGui(ui, scheduler, messages, second, kits, kit, guard).open();
        time.advanceTicks(1);
        assertThat(firstScreen.isOpen()).isTrue();
        assertThat(secondScreen.isOpen()).isTrue();
        for (var player : new PlayerMock[]{first, second}) {
            assertThat(player.getOpenInventory().getItem(0)).isEqualTo(new ItemStack(Material.EMERALD, 3));
            click(server, player, 0, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
            assertThat(emeralds(player)).isEqualTo(3);
            assertThat(player.getOpenInventory().getItem(0).isEmpty()).isTrue();
        }
        click(server, first, 45, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);
        assertThat(firstScreen.isOpen()).isFalse();
        assertThat(kits.deserializeItems(kits.getKit(kit.getName()).getItems())).isEmpty();
        assertThat(emeralds(first)).isEqualTo(3);

        ItemStack contribution = new ItemStack(Material.GOLDEN_APPLE, 2);
        second.getInventory().setItem(9, contribution);
        click(server, second, 54, ClickType.SHIFT_RIGHT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
        assertThat(second.getInventory().contains(Material.GOLDEN_APPLE)).isFalse();
        assertThat(second.getOpenInventory().getItem(0)).isEqualTo(contribution);
        click(server, second, 45, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);
        assertThat(secondScreen.isOpen()).isFalse();
        assertThat(emeralds(first) + emeralds(second)).isEqualTo(3);
        assertThat(second.getInventory().all(Material.GOLDEN_APPLE).values()).singleElement().isEqualTo(contribution);
        kits.loadKits();
        assertThat(kits.deserializeItems(kits.getKit(kit.getName()).getItems())).isEmpty();
        new MessageAssertions(messages).assertMessage(second, messages.key("kits.editor.save_file_changed"),
                Arg.string("kit", kit.getName()));
    }

    private static long emeralds(PlayerMock player) {
        return Stream.of(player.getInventory().getStorageContents())
                .filter(stack -> stack != null && stack.getType() == Material.EMERALD)
                .mapToLong(ItemStack::getAmount).sum();
    }

    private static void click(ServerMock server, PlayerMock player, int slot, ClickType type, InventoryAction action) {
        server.getPluginManager().callEvent(new InventoryClickEvent(player.getOpenInventory(), InventoryType.SlotType.CONTAINER,
                slot, type, action));
    }
}
