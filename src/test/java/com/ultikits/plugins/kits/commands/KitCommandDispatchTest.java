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
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
                + "To change its contents, put the new items in your inventory and create another kit with /kits create.");
        assertThat(admin.getOpenInventory().getTopInventory()).isNull();
        assertThat(Files.readAllBytes(file("open"))).isEqualTo(original);
        var kit = kits.getKit("open");
        assertThatThrownBy(() -> new KitEditorGui(ui, scheduler, messages, admin, kits, kit, guard))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("open");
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
        server.getPluginManager().callEvent(new InventoryClickEvent(admin.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, 45, ClickType.LEFT, InventoryAction.PICKUP_ALL));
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
