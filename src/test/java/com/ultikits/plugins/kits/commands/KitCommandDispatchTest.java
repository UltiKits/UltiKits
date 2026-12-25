package com.ultikits.plugins.kits.commands;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.gui.EditorInventoryGuard;
import com.ultikits.plugins.kits.gui.KitEditorGui;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.utils.EconomyUtils;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Runs {@code /kits} through the registered command, with the module's real service and kit files. */
@UltiToolsTest(UltiKits.class)
class KitCommandDispatchTest {
    @Autowired
    private UltiKits plugin;
    @Autowired
    private KitService kits;
    @Autowired
    private KitsConfig config;
    @Autowired
    private UiService ui;
    @Autowired
    private Scheduler scheduler;
    @Autowired
    private Messages messages;
    @Autowired
    private EditorInventoryGuard guard;
    private ServerMock server;
    private PlayerMock admin;

    @BeforeEach
    void setUp(ServerMock server) {
        this.server = server;
        language("en");
        config.setEnabled(true);
        admin = server.addPlayer();
        admin.setOp(true);
    }

    @AfterEach
    void removeKits() throws IOException {
        for (String name : List.of("damaged", "open", "restricted")) {
            Files.deleteIfExists(file(name));
        }
        config.setEnabled(true);
        kits.loadKits();
    }

    static Stream<String> unreadableItems() throws IOException {
        return Stream.of(
                "not base64!",
                "AAAA",
                Base64.getEncoder().encodeToString(stream(1, "not an item")),
                Base64.getEncoder().encodeToString(stream(3, null)),
                Base64.getEncoder().encodeToString(stream(-1, null)),
                Base64.getEncoder().encodeToString(stream(Integer.MAX_VALUE, null)));
    }

    /** A stream announcing {@code count} items and holding one entry. */
    private static byte[] stream(int count, Object entry) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var output = new BukkitObjectOutputStream(bytes)) {
            output.writeInt(count);
            output.writeObject(entry);
        }
        return bytes.toByteArray();
    }

    @ParameterizedTest
    @MethodSource("unreadableItems")
    void editRefusesAKitWhoseItemsCannotBeReadAndLeavesItsFileAlone(String items) throws IOException {
        byte[] original = write("damaged", "# keep me\nitems: \"" + items + "\"\n");

        assertThat(server.dispatchCommand(admin, "kits edit damaged")).isTrue();
        new TestTime(server).advanceTicks(1);

        assertThat(replies(admin)).containsExactly("Kit damaged was not opened: its stored items could not be read, "
                + "and saving would replace them. The kit file is unchanged; the server log names the reason. "
                + "Restore the file from a backup, or set items to \"\" to start with an empty kit, then run /kits reload.");
        assertThat(admin.getOpenInventory().getTopInventory()).isNull();
        assertThat(Files.readAllBytes(file("damaged"))).isEqualTo(original);
    }

    @Test
    void theEditorItselfNeverOpensOverItemsThatCannotBeRead() throws IOException {
        write("damaged", "items: \"AAAA\"\n");
        var kit = kits.getKit("damaged");

        assertThatThrownBy(() -> new KitEditorGui(ui, scheduler, messages, admin, kits, kit, guard))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("damaged");
    }

    @Test
    void editStillOpensAKitWithoutItems() throws IOException {
        write("open", "items: \"\"\n");

        server.dispatchCommand(admin, "kits edit open");
        new TestTime(server).advanceTicks(1);

        assertThat(replies(admin)).isEmpty();
        assertThat(admin.getOpenInventory().getItem(45).getType()).isEqualTo(Material.EMERALD);
        admin.closeInventory();
    }

    @ParameterizedTest
    @MethodSource("unreadableItems")
    void claimingAKitWhoseItemsCannotBeReadGivesNothingAndSaysItIsEmpty(String items) throws IOException {
        write("damaged", "items: \"" + items + "\"\n");

        server.dispatchCommand(admin, "kits claim damaged");

        assertThat(replies(admin)).containsExactly("Kit is empty");
        assertThat(admin.getInventory().isEmpty()).isTrue();
        assertThat(kits.getRemainingCooldown(admin, kits.getKit("damaged"))).as("not recorded as claimed").isZero();
    }

    @Test
    void editRefusesAKitWithMoreStacksThanTheEditorShowsAndLeavesItsFileAlone() throws IOException {
        byte[] original = write("open", "# keep me\nitems: \"" + stored(stones(46)) + "\"\n");

        assertThat(server.dispatchCommand(admin, "kits edit open")).isTrue();
        new TestTime(server).advanceTicks(1);

        assertThat(replies(admin)).containsExactly("Kit open was not opened: it stores 46 item stacks, but the editor "
                + "shows at most 45, and saving would delete the rest. The kit file is unchanged and the kit works as before. "
                + "To change its contents, back up the kit file outside the kits folder, set items to \"\" in the original, run /kits reload, then run /kits edit open.");
        assertThat(admin.getOpenInventory().getTopInventory()).isNull();
        assertThat(Files.readAllBytes(file("open"))).isEqualTo(original);
        var kit = kits.getKit("open");
        assertThatThrownBy(() -> new KitEditorGui(ui, scheduler, messages, admin, kits, kit, guard))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("open");
    }

    @Test
    void theRefusalOfAKitWithTooManyStacksGivesTheSameStepsInChinese() throws IOException {
        language("zh");
        write("open", "items: \"" + stored(stones(46)) + "\"\n");

        server.dispatchCommand(admin, "kits edit open");

        assertThat(replies(admin)).containsExactly("礼包 open 未打开：它保存了 46 组物品，而编辑器最多显示 45 组，继续保存会删掉其余的物品。"
                + "礼包文件未改变，礼包照常可用。如需更换内容，请先把礼包文件备份到 kits 文件夹之外，再把原文件的 items 改为 \"\"，"
                + "执行 /kits reload，再执行 /kits edit open。");
    }

    /** The steps the refusal gives: only the items change, and nobody pays for or uses up the kit while it is empty. */
    @Test
    void emptyingAnOversizedKitAndEditingItKeepsItsSettingsAndClaims() throws IOException {
        Economy economy = mock(Economy.class);
        when(economy.has(any(OfflinePlayer.class), anyDouble())).thenReturn(true);
        when(economy.withdrawPlayer(any(OfflinePlayer.class), anyDouble()))
                .thenReturn(new EconomyResponse(25, 75, EconomyResponse.ResponseType.SUCCESS, null));
        var vault = server.getPluginManager().getPlugin("Vault");
        if (vault == null) {
            vault = MockBukkit.createMockPlugin("Vault");
        }
        server.getServicesManager().register(Economy.class, economy, vault, ServicePriority.Normal);
        EconomyUtils.reset();
        try {
            String settings = """
                    # keep me
                    displayName: "&6Big"
                    description: ["&7Many stones"]
                    icon: DIAMOND
                    price: 25.0
                    levelRequired: 3
                    permission: "big.kit"
                    reBuyable: false
                    cooldown: 60
                    playerCommands: ["help"]
                    consoleCommands: ["say hi"]
                    items: ""
                    """;
            write("open", settings.replace("items: \"\"", "items: \"" + stored(stones(46)) + "\""));
            PlayerMock earlier = server.addPlayer();
            PlayerMock waiting = server.addPlayer();
            for (PlayerMock player : List.of(earlier, waiting)) {
                player.setOp(true);
                player.setLevel(3);
            }
            server.dispatchCommand(earlier, "kits claim open");
            assertThat(replies(earlier)).contains("Successfully claimed kit: open");
            verify(economy, times(1)).withdrawPlayer(any(OfflinePlayer.class), anyDouble());

            Files.writeString(file("open"), settings);
            server.dispatchCommand(admin, "kits reload");
            server.dispatchCommand(waiting, "kits claim open");
            assertThat(replies(waiting)).containsExactly("Kit is empty");
            verify(economy, times(1)).withdrawPlayer(any(OfflinePlayer.class), anyDouble());
            assertThat(kits.getRemainingCooldown(waiting, kits.getKit("open"))).as("not recorded as claimed").isZero();

            server.dispatchCommand(admin, "kits edit open");
            new TestTime(server).advanceTicks(1);
            replies(admin);
            admin.getOpenInventory().setCursor(new ItemStack(Material.EMERALD, 7));
            click(0, InventoryAction.PLACE_ALL);
            clickSave();
            assertThat(replies(admin)).containsExactly("Saved kit: open");
            server.dispatchCommand(admin, "kits reload");

            var before = YamlConfiguration.loadConfiguration(new StringReader(settings)).getValues(true);
            var after = YamlConfiguration.loadConfiguration(file("open").toFile()).getValues(true);
            before.remove("items");
            after.remove("items");
            assertThat(after).isEqualTo(before);
            assertThat(Files.readString(file("open"))).startsWith("# keep me\n");
            var kit = kits.getKit("open");
            assertThat(kits.readItems(kit)).containsExactly(new ItemStack(Material.EMERALD, 7));
            assertThat(kits.getRemainingCooldown(earlier, kit)).as("still recorded as claimed").isEqualTo(-1);
            server.dispatchCommand(waiting, "kits claim open");
            assertThat(replies(waiting)).contains("Successfully claimed kit: open");
            verify(economy, times(2)).withdrawPlayer(any(OfflinePlayer.class), eq(25.0));
        } finally {
            server.getServicesManager().unregister(Economy.class, economy);
            EconomyUtils.reset();
        }
    }

    @Test
    void aKitThatFillsTheEditorKeepsEveryStackWhenSaved() throws IOException {
        ItemStack[] full = stones(45);
        full[44].setAmount(99); // more than the item's own maximum, as another plugin can store it
        write("open", "items: \"" + stored(full) + "\"\n");

        saveUnchanged();

        assertThat(replies(admin)).containsExactly("Saved kit: open");
        kits.loadKits();
        assertThat(kits.deserializeItems(kits.getKit("open").getItems())).containsExactly(full);
    }

    /** Empty entries are not stacks, but they must not push a real stack out of the editor's range. */
    @Test
    void emptyEntriesNeverPushAStackOutOfTheEditor() throws IOException {
        ItemStack[] sparse = new ItemStack[60];
        sparse[2] = new ItemStack(Material.STONE);
        sparse[59] = new ItemStack(Material.EMERALD, 7);
        write("open", "items: \"" + stored(sparse) + "\"\n");

        saveUnchanged();

        assertThat(replies(admin)).containsExactly("Saved kit: open");
        assertThat(kits.deserializeItems(kits.getKit("open").getItems())).containsExactly(sparse[2], sparse[59]);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void saveKeepsAFileThatGrewWhileTheEditorWasOpen(boolean reloaded) throws IOException {
        write("open", "items: \"" + stored(stones(2)) + "\"\n");
        server.dispatchCommand(admin, "kits edit open");
        new TestTime(server).advanceTicks(1);
        String grown = "items: \"" + stored(stones(50)) + "\"\n";
        Files.writeString(file("open"), grown);
        if (reloaded) {
            kits.loadKits();
        }

        clickSave();

        assertThat(replies(admin)).singleElement().asString().startsWith("Kit open was not saved: its file changed on disk");
        assertThat(Files.readString(file("open"))).isEqualTo(grown);
    }

    @Test
    void aKitLargerThanTheEditorIsStillListedAndClaimedInFull() throws IOException {
        byte[] original = write("open", "displayName: Big\nitems: \"" + stored(stones(50)) + "\"\n");

        server.dispatchCommand(admin, "kits list");
        assertThat(replies(admin)).contains("open - Big");
        server.dispatchCommand(admin, "kits claim open");

        assertThat(replies(admin)).containsExactly("Successfully claimed kit: open");
        assertThat(Stream.of(admin.getInventory().getStorageContents()).filter(Objects::nonNull)
                .mapToInt(ItemStack::getAmount).sum()).isEqualTo(Stream.of(stones(50)).mapToInt(ItemStack::getAmount).sum());
        assertThat(Files.readAllBytes(file("open"))).isEqualTo(original);
    }

    @ParameterizedTest
    @ValueSource(strings = {"edit", "claim"})
    void theLogNamesTheKitAndFileWhoseItemsCannotBeRead(String action) throws IOException {
        write("damaged", "items: \"not base64!\"\n");
        var lines = new ArrayList<String>();
        var handler = new Handler() {
            @Override
            public void publish(LogRecord entry) {
                lines.add(entry.getMessage());
            }

            @Override
            public void flush() {
                // Nothing is buffered.
            }

            @Override
            public void close() {
                // Nothing to release.
            }
        };
        Logger root = Logger.getLogger("");
        root.addHandler(handler);
        plugin().getLogger().addHandler(handler);
        try {
            server.dispatchCommand(admin, "kits " + action + " damaged");
        } finally {
            root.removeHandler(handler);
            plugin().getLogger().removeHandler(handler);
        }

        assertThat(lines.stream().distinct().filter(line -> line.contains("Failed to deserialize"))).singleElement().asString()
                .contains("Failed to deserialize the items of kit damaged (file damaged.yml): IllegalArgumentException: ");
    }

    /** One more stone per stack, so a lost or reordered stack shows. */
    private static ItemStack[] stones(int stacks) {
        return IntStream.range(0, stacks).mapToObj(index -> new ItemStack(Material.STONE, index + 1)).toArray(ItemStack[]::new);
    }

    private String stored(ItemStack[] items) {
        return kits.serializeItems(items).replaceAll("\\s", "");
    }

    private void saveUnchanged() {
        server.dispatchCommand(admin, "kits edit open");
        new TestTime(server).advanceTicks(1);
        clickSave();
    }

    private void clickSave() {
        click(45, InventoryAction.PICKUP_ALL);
    }

    private void click(int slot, InventoryAction action) {
        server.getPluginManager().callEvent(new InventoryClickEvent(admin.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, slot, ClickType.LEFT, action));
        new TestTime(server).advanceTicks(3);
    }

    @Test
    void claimSuggestsTheKitsThePlayerCanListAndEditAndDeleteSuggestAll() throws IOException {
        write("open", "price: 0\n");
        write("restricted", "permission: kits.vip\n");
        var player = server.addPlayer();
        player.addAttachment(plugin(), "ultikits.kits.use", true);

        assertThat(complete(player, "kits claim ")).contains("open").doesNotContain("restricted")
                .containsExactlyInAnyOrderElementsOf(kits.getAvailableKits(player).stream().map(kit -> kit.getName()).toList());
        assertThat(complete(player, "kits edit ")).contains("open", "restricted");
        assertThat(complete(player, "kits delete ")).contains("open", "restricted");

        player.addAttachment(plugin(), "kits.vip", true);
        assertThat(complete(player, "kits claim ")).contains("open", "restricted");
    }

    @ParameterizedTest
    @CsvSource({"true,=== UltiKits ===,9", "false,The kit system is currently disabled on this server,2"})
    void anUnknownSubcommandGetsTheFrameworkReplyThenTheHelpHandler(boolean enabled, String second, int lines) {
        config.setEnabled(enabled);

        server.dispatchCommand(admin, "kits something");

        List<String> replies = replies(admin);
        assertThat(replies).hasSize(lines);
        assertThat(replies.get(0)).isEqualTo("Unknown command, please enter /kits help for help");
        assertThat(replies.get(1)).isEqualTo(second);
    }

    private List<String> complete(PlayerMock player, String line) {
        return server.getCommandMap().tabComplete(player, line);
    }

    private byte[] write(String name, String yaml) throws IOException {
        Files.createDirectories(file(name).getParent());
        Files.writeString(file(name), yaml);
        kits.loadKits();
        assertThat(kits.getKit(name)).isNotNull();
        return Files.readAllBytes(file(name));
    }

    private Path file(String name) {
        return Path.of(plugin.getResourceFolderPath(), "kits", name + ".yml");
    }

    private JavaPlugin plugin() {
        return (JavaPlugin) server.getPluginManager().getPlugin("UltiTools");
    }

    private void language(String code) {
        plugin().getConfig().set("language", code);
        plugin().getConfig().set("fallback-language", code);
    }

    private static List<String> replies(PlayerMock player) {
        List<String> replies = new ArrayList<>();
        for (var message = player.nextComponentMessage(); message != null; message = player.nextComponentMessage()) {
            replies.add(PlainTextComponentSerializer.plainText().serialize(message));
        }
        return replies;
    }
}
