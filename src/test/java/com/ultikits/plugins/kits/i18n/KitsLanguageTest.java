package com.ultikits.plugins.kits.i18n;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.commands.KitCommands;
import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.gui.EditorInventoryGuard;
import com.ultikits.plugins.kits.gui.KitBrowserGui;
import com.ultikits.plugins.kits.gui.KitEditorGui;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.command.CmdExecutor;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.GridSlot;
import com.ultikits.ultitools.ui.UiService;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.ServerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiKits.class)
class KitsLanguageTest {
    @Autowired
    private UltiKits plugin;
    @Autowired
    private KitService kits;
    @Autowired
    private Messages messages;
    @Autowired
    private KitsConfig config;
    @Autowired
    private UiService ui;
    @Autowired
    private Scheduler scheduler;
    @Autowired
    private EditorInventoryGuard guard;
    @Autowired
    private Clock clock;

    @BeforeEach
    void useClientLanguage(ServerMock server) {
        var framework = (JavaPlugin) server.getPluginManager().getPlugin("UltiTools");
        framework.getConfig().set("language", "auto");
        framework.getConfig().set("fallback-language", "en");
        assertThat(UltiKits.getCommandManager().getPluginByLabel("kits")).isSameAs(plugin);
        assertThat(UltiKits.getCommandManager().getPluginByLabel("kit")).isSameAs(plugin);
    }

    @ParameterizedTest
    @CsvSource({"en-US,Claim a kit,Kit management command", "zh-CN,领取礼包,礼包管理命令"})
    void helpShowsEveryLineInTheClientLanguage(String tag, String claim, String description, ServerMock server) {
        var player = server.addPlayer();
        player.setOp(true);
        player.setLocale(Locale.forLanguageTag(tag));
        assertThat(server.dispatchCommand(player, "kits help")).isTrue();
        var replies = new MessageAssertions(messages);
        replies.assertMessage(player, messages.key("kits.help.header"));
        for (String action : List.of("open", "claim", "list", "edit", "create", "delete", "reload")) {
            String command = action.equals("open") ? "/kits" : "/kits " + action;
            if (List.of("claim", "edit", "create", "delete").contains(action)) {
                command += " <name>";
            }
            var lineDescription = messages.key("kits.help." + action);
            assertThat(messages.isDefined(lineDescription, Locale.forLanguageTag(tag))).isTrue();
            if (action.equals("claim")) {
                assertThat(plain(messages.render(lineDescription, player))).isEqualTo(claim);
            }
            replies.assertMessage(player, messages.key("kits.help.line"), Arg.string("command", command),
                    Arg.text("description", Text.of(lineDescription)));
        }
        assertThat(player.nextComponentMessage()).isNull();
        String key = KitCommands.class.getAnnotation(CmdExecutor.class).description();
        assertThat(plain(messages.render(messages.key(key), player))).isEqualTo(description);
    }

    @ParameterizedTest
    @CsvSource({"en-US,Click to save kit contents", "zh-CN,点击保存礼包内容"})
    void editorSaveHintRendersInTheClientLanguage(String tag, String expected, ServerMock server) {
        var player = server.addPlayer();
        player.setLocale(Locale.forLanguageTag(tag));
        var session = new KitEditorGui(ui, scheduler, messages, player, kits, kits.getKit("starter"), guard).open();
        new TestTime(server).advanceTicks(1);
        assertThat(player.getOpenInventory().getItem(53).getType()).isEqualTo(Material.EMERALD);
        var title = messages.render(session.current().title(), player);
        assertThat(title.color().value()).isEqualTo(0x243651);
        assertThat(plain(title)).isEqualTo(tag.equals("en-US") ? "Starter Kit" : "新手礼包");
        var icon = session.current().item(GridSlot.ofIndex(53)).orElseThrow().icon();
        assertThat(icon.lore()).extracting(line -> plain(messages.render(line, player))).containsExactly(expected);
    }

    @ParameterizedTest
    @CsvSource({"en-US,Starter Kit,A kit for new players,Basic gear and tools", "zh-CN,新手礼包,新手专属礼包,包含基础装备和工具"})
    void stockChineseStarterGetsLocalizedWithoutRewritingTheExistingFile(String tag, String title, String description,
                                                                         String gear, ServerMock server, com.ultikits.ultitools.testkit.ui.TestDialogs dialogs) throws IOException {
        Path starter = Path.of(plugin.getResourceFolderPath(), "kits", "starter.yml");
        byte[] original;
        try (var shippedChineseStarter = UltiKits.class.getResourceAsStream("/kits/zh/starter.yml")) {
            assertThat(shippedChineseStarter).isNotNull();
            original = shippedChineseStarter.readAllBytes();
        }
        Files.write(starter, original);
        kits.loadKits();
        var player = server.addPlayer();
        player.setOp(true);
        player.setLocale(Locale.forLanguageTag(tag));
        assertThat(server.dispatchCommand(player, "kits list")).isTrue();
        var replies = new MessageAssertions(messages);
        replies.assertMessage(player, messages.key("kits.list.title"));
        replies.assertMessage(player, messages.key("kits.list.entry"), Arg.string("kit", "starter"),
                Arg.text("display", Text.of(messages.key("kits.starter.title"))));
        assertThat(plain(messages.render(messages.key("kits.starter.title"), player))).isEqualTo(title);
        var opening = new KitBrowserGui(ui, messages, player, kits, config, clock, 0).open(scheduler);
        var time = new TestTime(server);
        time.advanceUntil(opening, java.time.Duration.ofSeconds(5)).orElseThrow();
        time.advanceTicks(4);
        assertThat(kits.getKit("starter").getIcon()).isEqualToIgnoringCase("GRASS_BLOCK");
        assertThat(dialogs.layout(player).orElseThrow().lines()).contains(title);
        dialogs.clickKey(player, "kit-starter");
        time.advanceTicks(4);
        assertThat(dialogs.layout(player).orElseThrow().lines()).contains(title, description, gear);
        assertThat(Files.readAllBytes(starter)).isEqualTo(original);
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }
}
