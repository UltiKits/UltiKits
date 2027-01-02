package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.plugins.kits.service.ClaimSnapshot;
import com.ultikits.plugins.kits.entity.KitClaimData;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.*;
import com.ultikits.ultitools.ui.layout.*;
import com.ultikits.ultitools.testkit.ui.TestLayout;
import org.bukkit.inventory.ItemStack;
import com.ultikits.ultitools.testkit.ui.TestDialogs;

import com.ultikits.ultitools.utils.EconomyUtils;
import net.kyori.adventure.text.Component;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@UltiToolsTest(value = UltiKits.class, config = @ConfigOverride(module = UltiKits.class,
        entity = KitsConfig.class, key = "kits_per_page", value = "7"))
class KitBrowserGuiTest {
    @Test
    void opensPanel() {
        open(0);
        time.advanceTicks(4);
        assertThat(dialogs.layout(player)).isPresent();
    }
    @Autowired
    private KitService kits;
    @Autowired
    private KitsConfig config;
    @Autowired
    private UiService ui;
    @Autowired
    private Messages messages;
    @Autowired
    private Scheduler scheduler;
    @Autowired
    private Clock clock;
    private PlayerMock player;
    private TestTime time;
    private ServerMock server;
    private Economy economy;
    private TestDialogs dialogs;
    private UiSession<Ack> activeBrowser;

    @ConfigureTestBeans
    static void controlClaimOutcomesAndWallClock(BeanOverrides beans) {
        beans.replace(UltiKits.class, KitService.class, mock(KitService.class));
        beans.replace(UltiKits.class, Clock.class, new BrowserClock());
    }

    @BeforeEach
    void setup(ServerMock server, TestDialogs dialogs) {
        this.dialogs = dialogs;
        this.server = server;
        time = new TestTime(server);
        player = server.addPlayer();
        player.setLocale(Locale.US);
        player.setOp(true);
        config.setKitsPerPage(7);
        var core = (JavaPlugin) server.getPluginManager().getPlugin("UltiTools");
        core.getConfig().set("language", "en");
        core.getConfig().set("fallback-language", "en");
        config.setEnabled(true);
        reset(kits);
        when(kits.loadClaims(player.getUniqueId())).thenReturn(new ClaimSnapshot(List.of()));
        ((BrowserClock) clock).now = 0;
        EconomyUtils.reset();
    }

    @AfterEach
    void clearEconomy() {
        if (economy != null) {
            server.getServicesManager().unregister(Economy.class, economy);
        }
        EconomyUtils.reset();
    }

    @ParameterizedTest
    @CsvSource({"0,0,1,1", "7,0,1,1", "8,0,1,2", "17,1,2,3", "17,2,3,3", "17,9,3,3", "17,-1,1,3"})
    void clampsPageAndShowsOnlyTheIntendedKitsAndArrows(int count, int requestedPage, int page, int pages) {
        var catalogue = IntStream.range(0, count).mapToObj(index -> kit("kit" + index)).toList();
        when(kits.getAvailableKits(player)).thenReturn(catalogue);
        var session = open(requestedPage);
        assertThat(dialogs.layout(player).orElseThrow().targets().stream()
                .map(t -> t.key()).filter(k -> k != null && k.startsWith("kit-")))
                .containsExactlyElementsOf(catalogue.stream().skip((page - 1) * 7L).limit(7)
                        .map(k -> "kit-" + k.getName()).toList());
        if (pages > 1) assertThat(lines()).contains(page + "/" + pages);
        else if (count > 0) assertThat(lines()).doesNotContain("1/1");
        else assertThat(lines()).contains("No kits available");
    }

    @ParameterizedTest
    @CsvSource({"chest,CHEST", "grass_block,OAK_SAPLING", "diamond,DIAMOND", "NOT_A_REAL_ITEM,BUNDLE"})
    void kitIconResolvesMaterialAndRendersLegacyText(String configured, Material material) {
        var kit = kit("first");
        kit.setIcon(configured);
        kit.setDescription(List.of("&aFirst detail", "&7Second detail"));
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        open(0);
        assertThat(KitBrowserGui.material(configured)).isEqualTo(material);
        click("kit-first");
        assertThat(lines()).contains("first", "First detail", "Second detail", "Price: Free", "Status: Available");
    }

    @ParameterizedTest
    @CsvSource({
            "10,9,100,false,false,1000,Level too low,100.0", "10,10,100,false,false,1000,No economy on this server,100.0",
            "10,11,100,true,false,-1,Insufficient balance,100 Coins", "10,10,100,true,true,-1,Claimed,100 Coins",
            "10,10,100,true,true,-500,Claimed,100 Coins", "10,11,100,true,true,1000,Cooldown: 1s,100 Coins",
            "10,11,100,true,true,0,Available,100 Coins", "0,0,0,false,false,0,Available,Free"})
    void statusReflectsLevelThenEconomyThenCooldown(int required, int level, double price, boolean vault, boolean affordable,
                                                    long cooldown, String status, String formattedPrice) {
        var kit = kit("first");
        kit.setPrice(price);
        kit.setLevelRequired(required);
        player.setLevel(level);
        if (vault) {
            economy(affordable);
        }
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        kit.setReBuyable(cooldown >= 0);
        if (cooldown != 0) when(kits.loadClaims(player.getUniqueId())).thenReturn(new ClaimSnapshot(
                List.of(KitClaimData.builder().kitName("FIRST").lastClaim(cooldown).build())));
        when(kits.formatCooldown(cooldown, player)).thenReturn(Component.text("1s"));
        open(0);
        click("kit-first");
        var lore = lines();
        assertThat(lore).contains("Price: " + formattedPrice, "Status: " + status);
        if (required > 0) {
            assertThat(lore).contains("Level Required: " + required);
        } else {
            assertThat(lore).noneMatch(line -> line.startsWith("Level Required"));
        }
    }

    @Test
    void reloadUsesCurrentLevelInRefusal() {
        var displayed = kit("first");
        displayed.setLevelRequired(5);
        player.setLevel(10);
        when(kits.getAvailableKits(player)).thenReturn(List.of(displayed));
        open(0);

        click("kit-first");
        var current = kit("first");
        current.setLevelRequired(15);
        when(kits.getKit("first")).thenReturn(current);
        when(kits.claimKit(player, "first")).thenReturn(KitService.ClaimResult.INSUFFICIENT_LEVEL);
        claim();
        time.advanceTicks(3);

        new MessageAssertions(messages).assertMessage(player, messages.key("kits.claim.level_too_low"),
                Arg.number("level", 15));
    }

    @Test
    void reloadUsesCurrentCooldownInRefusal() {
        var displayed = kit("first");
        displayed.setReBuyable(true);
        displayed.setCooldown(60);
        when(kits.getAvailableKits(player)).thenReturn(List.of(displayed));
        when(kits.loadClaims(player.getUniqueId())).thenReturn(new ClaimSnapshot(
                List.of(KitClaimData.builder().kitName("first").lastClaim(-50000L).build())));
        when(kits.formatCooldown(10000L, player)).thenReturn(Component.text("10s"));
        open(0);

        var current = kit("first");
        current.setReBuyable(true);
        current.setCooldown(90);
        when(kits.getKit("first")).thenReturn(current);
        when(kits.claimKit(player, "first")).thenReturn(KitService.ClaimResult.ON_COOLDOWN);
        when(kits.getRemainingCooldown(player, current)).thenReturn(40000L);
        when(kits.formatCooldown(40000L, player)).thenReturn(Component.text("40s"));
        claim();
        time.advanceTicks(3);

        new MessageAssertions(messages).assertMessage(player, messages.key("kits.claim.on_cooldown"),
                Arg.component("remaining", Component.text("40s")));
    }

    @ParameterizedTest
    @EnumSource(KitService.ClaimResult.class)
    void claimsExactlyOnceAndRendersEveryOutcome(KitService.ClaimResult result) {
        var kit = kit("first");
        kit.setLevelRequired(15);
        player.setLevel(15);
        when(kits.getKit("first")).thenReturn(kit);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.claimKit(player, kit.getName())).thenReturn(result);
        var session = open(0);
        claim();
        time.advanceTicks(3);
        verify(kits).claimKit(player, kit.getName());
        var assertion = new MessageAssertions(messages);
        switch (result) {
            case SUCCESS -> assertion.assertMessage(player, messages.key("kits.claim.success"),
                    Arg.text("kit", Text.literal(Component.text("first"))));
            case NOT_FOUND -> assertion.assertMessage(player, messages.key("kits.kit.not_found"), Arg.string("kit", "first"));
            case INSUFFICIENT_LEVEL -> assertion.assertMessage(player, messages.key("kits.claim.level_too_low"), Arg.number("level", 15));
            case ON_COOLDOWN -> assertion.assertMessage(player, messages.key("kits.claim.on_cooldown"), Arg.component("remaining", Component.text("0s")));
            case SYSTEM_DISABLED -> assertion.assertMessage(player, messages.key("kits.disabled"));
            default -> assertion.assertMessage(player, messages.key("kits.claim." + result.name().toLowerCase(Locale.ROOT)));
        }
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(lines()).isNotEmpty();
        assertThat(dialogs.layout(player).orElseThrow().targets()).anyMatch(t -> "ack".equals(t.key()));
        click("ack");
        assertThat(session.isOpen()).isEqualTo(result != KitService.ClaimResult.SUCCESS);
    }

    @ParameterizedTest
    @CsvSource({"0,20,Free", "10,20,10 Coins", "20,0,20 Coins", "20,10,20 Coins"})
    void changedPriceRequiresAnotherClick(double original, int updated, String label) {
        economy(true);
        when(economy.format(anyDouble())).thenAnswer(call -> call.getArgument(0, Double.class).intValue() + " Coins");
        var displayed = kit("first");
        displayed.setPrice(original);
        when(kits.getAvailableKits(player)).thenReturn(List.of(displayed));
        var session = open(0);
        click("kit-first");
        assertThat(lines()).contains("Price: " + label);
        if (original > 0) click("claim-first");
        var current = kit("first");
        current.setPrice(updated);
        when(kits.getKit("first")).thenReturn(current);
        when(kits.getAvailableKits(player)).thenReturn(List.of(current));
        when(kits.claimKit(player, "first")).thenReturn(KitService.ClaimResult.SUCCESS);
        if (original > 0) click("pay-first"); else click("claim-first");
        time.advanceTicks(3);
        verify(kits, never()).claimKit(player, "first");
        var assertion = new MessageAssertions(messages);
        assertion.assertMessage(player, messages.key("kits.claim.price_changed"));
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(session.isOpen()).isFalse();

        open(0);
        claim();
        time.advanceTicks(3);
        verify(kits).claimKit(player, "first");
        assertion.assertMessage(player, messages.key("kits.claim.success"),
                Arg.text("kit", Text.literal(Component.text("first"))));
        if (updated > 0) {
            assertion.assertMessage(player, messages.key("kits.claim.charged"), Arg.string("price", updated + " Coins"));
        }
        assertThat(player.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void successfulPaidClaimShowsDebitOnlyWithEconomy(boolean vault) {
        var kit = kit("first");
        kit.setPrice(100.0);
        if (vault) {
            economy(true);
        }
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.claimKit(player, kit.getName())).thenReturn(KitService.ClaimResult.SUCCESS);
        var session = open(0);
        claim();
        time.advanceTicks(3);
        var assertion = new MessageAssertions(messages);
        assertion.assertMessage(player, messages.key("kits.claim.success"), Arg.text("kit", Text.literal(Component.text("first"))));
        if (vault) {
            assertion.assertMessage(player, messages.key("kits.claim.charged"), Arg.string("price", "100 Coins"));
        }
        assertThat(player.nextComponentMessage()).isNull();
        click("ack");
        assertThat(session.isOpen()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"50,49", "200,199", "5000,4999"})
    void debounceReadsLiveConfigAndIncludesTheBoundary(int cooldown, long stillBlocked) {
        var kit = kit("first");
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.claimKit(player, kit.getName())).thenReturn(KitService.ClaimResult.SYSTEM_DISABLED);
        open(0);
        claim();
        time.advanceTicks(3);
        new MessageAssertions(messages).assertMessage(player, messages.key("kits.disabled"));
        config.setClickCooldownMs(cooldown);
        ((BrowserClock) clock).now = stillBlocked;
        claim();
        time.advanceTicks(3);
        verify(kits, times(1)).claimKit(player, kit.getName());
        assertThat(player.nextComponentMessage()).isNull();
        ((BrowserClock) clock).now = cooldown;
        claim();
        time.advanceTicks(3);
        verify(kits, times(2)).claimKit(player, kit.getName());
        new MessageAssertions(messages).assertMessage(player, messages.key("kits.disabled"));
        config.setClickCooldownMs(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en-US", "zh-CN"})
    void fullPanelFitsAndReturnsToOriginalPage(String language) {
        config.setKitsPerPage(28);
        server.getPluginManager().getPlugin("UltiTools").getConfig().set("language", "auto");
        player.setLocale(Locale.forLanguageTag(language));
        var all = IntStream.range(0, 16).mapToObj(i -> kit("kit" + i)).toList();
        for (var k : all) {
            k.setDisplayName("W".repeat(100));
            k.setDescription(List.of("&n&o&m&0Long\ntext"));
            k.setPrice(3000);
            when(kits.readItems(k)).thenReturn(IntStream.range(0, 9)
                    .mapToObj(i -> new org.bukkit.inventory.ItemStack(Material.DIAMOND, 64))
                    .toArray(org.bukkit.inventory.ItemStack[]::new));
        }
        when(kits.getAvailableKits(player)).thenReturn(all);
        open(1);
        var offer = new KitBrowserGui.Offer("kit8", 3000, "");
        checkSize("list", KitBrowserGui.State.list(1));
        checkSize("items", new KitBrowserGui.State(1, offer, 0, false, List.of()));
        checkSize("pay", new KitBrowserGui.State(1, offer, 0, true, List.of()));
        assertThat(lines()).contains(language.startsWith("zh") ? "礼包列表" : "Kit List");
        assertThat(lines()).contains("2/2");
        assertThat(dialogs.layout(player).orElseThrow().targets().stream()
                .filter(t -> t.key() != null && t.key().startsWith("kit-"))).hasSize(8);
        click("kit-kit8");
        assertThat(lines()).contains("1/3", "64 × Diamond");
        click(pager());
        assertThat(lines()).contains("2/3", "64 × Diamond");
        click("back-kit8");
        assertThat(lines()).contains("2/2");
    }

    @Test
    void plainDetailsKeepTranslationsAndUseNativeWhiteAcrossPages() {
        var kit = kit("starter");
        kit.setDisplayName("&aStarter Kit");
        kit.setLevelRequired(5);
        kit.setDescription(List.of("&7Basic gear", "More"));
        when(kits.getKit("starter")).thenReturn(kit);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.readItems(kit)).thenReturn(new ItemStack[]{new ItemStack(Material.STONE)});
        var browser = new KitBrowserGui(ui, messages, player, kits, config, clock, 0);
        var list = (Choice<?>) ((Layout<?>) browser.view(KitBrowserGui.State.list(0))).fallback();
        assertNativeWhite(messages.render(list.options().getFirst().label(), player));
        var offer = new KitBrowserGui.Offer("starter", 0, "");
        for (int page = 0; page < 2; page++) {
            var layout = (Layout<?>) browser.view(new KitBrowserGui.State(0, offer, page, false, List.of()));
            var choice = (Choice<?>) layout.fallback();
            assertThat(choice.options()).hasSize(3).allSatisfy(o -> assertNativeWhite(messages.render(o.label(), player)));
            var lines = choice.body().stream().map(t -> messages.render(t, player)).toList();
            lines.forEach(KitBrowserGuiTest::assertNativeWhite);
            if (page == 1) assertThat(lines.toString()).contains("TranslatableComponent", "block.minecraft.stone");
        }
    }

    private static void assertNativeWhite(Component line) {
        assertThat(line.color() == null || line.color().value() == 0xffffff).as("%s", line).isTrue();
        line.children().forEach(KitBrowserGuiTest::assertNativeWhite);
    }

    @Test
    void darkCardsAndDetailsKeepNativeNamesOutOfPanelText() {
        var kit = kit("first");
        kit.setDisplayName("&0&o&nDark\nname");
        var book = new ItemStack(Material.ENCHANTED_BOOK);
        var stored = (org.bukkit.inventory.meta.EnchantmentStorageMeta) book.getItemMeta();
        stored.addStoredEnchant(org.bukkit.enchantments.Enchantment.SHARPNESS, 3, true);
        book.setItemMeta(stored);
        var potion = new ItemStack(Material.POTION);
        var brew = (org.bukkit.inventory.meta.PotionMeta) potion.getItemMeta();
        brew.setBasePotionType(org.bukkit.potion.PotionType.HEALING);
        potion.setItemMeta(brew);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.readItems(kit)).thenReturn(new ItemStack[]{book, potion});
        var browser = new KitBrowserGui(ui, messages, player, kits, config, clock, 0);
        var list = (Layout<?>) browser.view(KitBrowserGui.State.list(0));
        assertThat(list.theme()).isSameAs(Theme.DARK);
        assertThat(messages.render(list.title(), player).color()).isNull();
        var fallback = (Choice<?>) list.fallback();
        assertThat(fallback.columns()).isEqualTo(1);
        var card = fallback.options().getFirst();
        assertThat(messages.render(card.label(), player)).isEqualTo(
                com.ultikits.plugins.kits.text.LegacyConfigText.text(kit.getDisplayName()));
        var summary = messages.render(card.tooltip(), player);
        assertThat(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacyAmpersand()
                .serialize(summary)).contains("&0", "Dark\nname", "&aFree", "&aAvailable");
        assertThat(fallback.explicitTheme()).isSameAs(Theme.DARK);
        assertThat(list.footer()).isNull();
        when(kits.getKit("first")).thenReturn(kit);
        var offer = new KitBrowserGui.Offer("first", 0, "");
        var detail = (Layout<?>) browser.view(new KitBrowserGui.State(0, offer, 0, false, List.of()));
        assertThat(detail.theme()).isSameAs(Theme.DARK);
        var choice = (Choice<?>) detail.fallback();
        assertThat(choice.options()).hasSize(2).allSatisfy(option ->
                assertThat(messages.render(option.label(), player)).isEqualTo(Component.text(
                        option.value() instanceof KitBrowserGui.Claim ? "Claim" : "Back")));
        assertThat(choice.body().stream().map(t -> messages.render(t, player).toString()))
                .anyMatch(t -> t.contains("item.minecraft.enchanted_book"));
        assertThat(browser.view(new KitBrowserGui.State(0, offer, 0, true, List.of())).explicitTheme())
                .isSameAs(Theme.DARK);
        assertThat(browser.view(new KitBrowserGui.State(0, null, 0, false, List.of(Text.plain("OK"))))
                .explicitTheme()).isSameAs(Theme.DARK);
        open(0);
        assertThat(lines()).contains("Dark name");
        click("kit-first");
        assertThat(String.join(" ", lines())).contains("Sharpness 3", "Healing")
                .doesNotContain("item.minecraft.", "block.minecraft.");
    }

    @Test
    void wrapsDescriptionsWithoutSplittingWords() {
        var kit = kit("first");
        kit.setDescription(List.of("mountains ".repeat(6), "山".repeat(40)));
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        open(0);
        click("kit-first");
        var collected = new java.util.ArrayList<String>();
        do {
            for (String row : lines()) {
                if (row.startsWith("mount") || row.startsWith("山")) collected.add(row);
            }
            if (!hasKey("pager.NEXT")) break;
            click("pager.NEXT");
        } while (collected.size() < 20);
        assertThat(collected).allMatch(row -> row.matches("(mountains ?)+|山+"));
        assertThat(String.join("", collected).replace(" ", "")).isEqualTo("mountains".repeat(6) + "山".repeat(40));
    }

    private String pager() {
        return dialogs.layout(player).orElseThrow().targets().stream()
                .filter(t -> t.clickable() && t.key() != null && !t.key().startsWith("kit-")
                        && !t.key().startsWith("back-") && !t.key().startsWith("claim-"))
                .findFirst().orElseThrow().key();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void pageTurnChecksLiveSwitch(boolean enabled) {
        var all = IntStream.range(0, 8).mapToObj(i -> kit("kit" + i)).toList();
        when(kits.getAvailableKits(player)).thenReturn(all);
        var session = open(0);
        config.setEnabled(enabled);
        click(pager());
        if (enabled) {
            assertThat(lines()).contains("2/2", "kit7");
        } else {
            assertThat(session.isOpen()).isFalse();
            new MessageAssertions(messages).assertMessage(player, messages.key("kits.disabled"));
        }
        verify(kits, never()).claimKit(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"no", "escape", "dead", "offline", "permission", "disabled", "removed", "timeout", "contents", "world", "kitPermission"})
    void paidClaimRequiresLiveConsent(String stop) {
        var kit = kit("first");
        kit.setPrice(10);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        open(0);
        click("kit-first");
        click("claim-first");
        assertThat(lines()).contains("Price: 10.0", "Pay 10.0 and claim");
        assertThat(dialogs.layout(player).orElseThrow().targets().stream().filter(t -> t.clickable()).map(t -> t.key()))
                .containsExactly("cancel-first", "pay-first");
        switch (stop) {
            case "no" -> click("cancel-first");
            case "escape" -> dialogs.close(player);
            case "dead" -> player.setHealth(0);
            case "offline" -> player.disconnect();
            case "timeout" -> time.advanceTicks(12001);
            case "permission" -> { player.setOp(false); click("pay-first"); }
            case "disabled" -> { config.setEnabled(false); click("pay-first"); }
            case "contents" -> { kit.setItems("replacement"); click("pay-first"); }
            case "world" -> player.teleport(server.addSimpleWorld("other").getSpawnLocation());
            case "kitPermission" -> {
                kit.setPermission("test.denied");
                player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), "test.denied", false);
                click("pay-first");
            }
            case "removed" -> { when(kits.getKit("first")).thenReturn(null); click("pay-first"); }
        }
        time.advanceTicks(4);
        verify(kits, never()).claimKit(any(), any());
    }

    @Test
    void plainDialogUsesTheSameOfferAndConfirmation() {
        var kit = kit("first");
        kit.setPrice(10);
        when(kits.getKit("first")).thenReturn(kit);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.claimKit(player, "first")).thenReturn(KitService.ClaimResult.SUCCESS);
        var browser = new KitBrowserGui(ui, messages, player, kits, config, clock, 0);
        UiPage.of(KitBrowserGui.State.list(0)).<Object>view(state -> {
            var intent = browser.view(state);
            return intent instanceof Layout<?> layout ? layout.fallback() : intent;
        }).onAsync((state, action) -> browser.navigate(scheduler, state, action)).show(ui, player);
        advance();
        var offer = new KitBrowserGui.Offer("first", 10, "");
        answer(new KitBrowserGui.Details(0, offer, 0));
        assertThat(dialogs.current(player).orElseThrow().body()).contains("Price: 10.0");
        answer(new KitBrowserGui.Claim(offer));
        assertThat(dialogs.current(player).orElseThrow().body()).contains("first", "Price: 10.0");
        answer(false);
        verify(kits, never()).getRemainingCooldown(any(), any());
        verify(kits, never()).loadClaims(any());
        answer(new KitBrowserGui.Claim(offer));
        verify(kits, never()).claimKit(any(), any());
        answer(true);
        verify(kits).claimKit(player, "first");
    }

    @Test
    void successfulClaimDoesNotCloseTheInventoryOpenedByTheNextTickReward() {
        var kit = kit("first");
        var rewardInventory = Bukkit.createInventory(null, 9);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.claimKit(player, kit.getName())).thenAnswer(call -> {
            scheduler.entity(player).runLater(Duration.ofMillis(50), () -> player.openInventory(rewardInventory));
            return KitService.ClaimResult.SUCCESS;
        });
        var browser = open(0);
        claim();
        time.advanceTicks(4);

        assertThat(browser.isOpen()).isFalse();
        assertThat(player.getOpenInventory().getTopInventory()).isSameAs(rewardInventory);
        verify(kits).claimKit(player, kit.getName());
    }

    @Test
    void browsingNeverQueriesIndividualCooldowns() {
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit("first"), kit("second")));
        open(0);
        click("kit-first");
        verify(kits).loadClaims(player.getUniqueId());
        click("back-first");
        verify(kits, times(2)).loadClaims(player.getUniqueId());
        verify(kits, never()).getRemainingCooldown(any(), any());
    }

    @Test
    void readsOffThreadAndRefreshesDetailsAfterRefusal() {
        var kit = kit("first");
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        var caller = Thread.currentThread();
        var updated = new ClaimSnapshot(List.of(KitClaimData.builder().kitName("FIRST").build()));
        when(kits.loadClaims(player.getUniqueId())).thenAnswer(call -> {
            assertThat(Thread.currentThread()).isNotSameAs(caller);
            return new ClaimSnapshot(List.of());
        }).thenReturn(updated);
        when(kits.claimKit(player, "first")).thenReturn(KitService.ClaimResult.ALREADY_CLAIMED);
        open(0);
        click("kit-first");
        assertThat(lines()).contains("Status: Available");
        click("claim-first");
        click("ack");
        assertThat(lines()).contains("Status: Claimed");
        verify(kits, times(2)).loadClaims(player.getUniqueId());
    }

    @Test
    void failedReadReportsFailureWithoutOpening() {
        when(kits.loadClaims(player.getUniqueId())).thenThrow(new IllegalStateException("storage offline"));
        var opening = new KitBrowserGui(ui, messages, player, kits, config, clock, 0).open(scheduler);
        assertThat(time.advanceUntil(opening, Duration.ofSeconds(5))).isEmpty();
        new MessageAssertions(messages).assertMessage(player, messages.key("kits.gui.load_failed"));
        assertThat(dialogs.current(player)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"permission", "dead", "disabled", "world", "offline"})
    void rechecksBeforeOpening(String reason) {
        var opening = new KitBrowserGui(ui, messages, player, kits, config, clock, 0).open(scheduler);
        switch (reason) {
            case "permission" -> player.setOp(false);
            case "offline" -> player.disconnect();
            case "dead" -> player.setHealth(0);
            case "disabled" -> config.setEnabled(false);
            case "world" -> player.teleport(server.addSimpleWorld("other").getSpawnLocation());
        }
        assertThat(time.advanceUntil(opening, Duration.ofSeconds(5))).isEmpty();
        assertThat(dialogs.current(player)).isEmpty();
    }

    @Test
    void onlyLatestPendingOpenCanShowForThisPlayer() {
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit("first")));
        var first = new KitBrowserGui(ui, messages, player, kits, config, clock, 0).open(scheduler);
        var second = new KitBrowserGui(ui, messages, player, kits, config, clock, 0).open(scheduler);
        var session = time.advanceUntil(second, Duration.ofSeconds(5)).orElseThrow();
        session.close();
        assertThat(time.advanceUntil(first, Duration.ofSeconds(5))).isEmpty();
        advance();
        assertThat(dialogs.current(player)).isEmpty();
    }

    @Test
    void cancelledReadEndsWithoutStorageFailureMessage() {
        when(kits.loadClaims(player.getUniqueId())).thenThrow(new java.util.concurrent.CancellationException());
        var opening = new KitBrowserGui(ui, messages, player, kits, config, clock, 0).open(scheduler);
        assertThat(time.advanceUntil(opening, Duration.ofSeconds(5))).isEmpty();
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void closingDuringPageLoadDoesNotReopenTheBrowser() {
        when(kits.getAvailableKits(player)).thenReturn(IntStream.range(0, 8).mapToObj(i -> kit("kit" + i)).toList());
        var session = open(0);
        var started = new java.util.concurrent.CompletableFuture<Void>();
        var release = new java.util.concurrent.CompletableFuture<Void>();
        var finished = new java.util.concurrent.CompletableFuture<Void>();
        when(kits.loadClaims(player.getUniqueId())).thenAnswer(call -> {
            started.complete(null);
            release.get(5, java.util.concurrent.TimeUnit.SECONDS);
            finished.complete(null);
            return new ClaimSnapshot(List.of());
        });
        try {
            dialogs.clickKey(player, pager());
            time.advanceUntil(started, Duration.ofSeconds(3));
            session.close();
        } finally {
            release.complete(null);
        }
        time.advanceUntil(finished, Duration.ofSeconds(3));
        advance();
        assertThat(session.isOpen()).isFalse();
        assertThat(dialogs.current(player)).isEmpty();
        verify(kits, times(2)).loadClaims(player.getUniqueId());
    }

    private UiSession<Ack> open(int page) {
        for (var k : kits.getAvailableKits(player)) when(kits.getKit(k.getName())).thenReturn(k);
        var pending = new KitBrowserGui(ui, messages, player, kits, config, clock, page).open(scheduler).toCompletableFuture();
        var session = time.advanceUntil(pending, Duration.ofSeconds(5)).orElseThrow();
        activeBrowser = session;
        advance();
        assertThat(session.isOpen()).isTrue();
        return session;
    }

    private void advance() {
        time.advanceTicks(4);
        time.advance(Duration.ofSeconds(1));
    }

    private void click(String key) {
        var before = dialogs.layout(player);
        dialogs.clickKey(player, key);
        advance();
        if (key.startsWith("pager.") || key.startsWith("back-") || key.equals("ack")) {
            long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
            while (activeBrowser.isOpen() && (dialogs.layout(player).isEmpty() || dialogs.layout(player).equals(before))) {
                assertThat(System.nanoTime()).as("page change after %s", key).isLessThan(deadline);
                // Dialog clicks expose no completion stage. Let the worker run before consuming another virtual tick.
                java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
                time.advanceTicks(1);
            }
            advance();
        }
    }

    private void answer(Object value) {
        dialogs.click(player, value);
        advance();
    }

    private void claim() {
        if (hasKey("ack")) click("ack");
        if (dialogs.layout(player).orElseThrow().targets().stream().anyMatch(t -> "kit-first".equals(t.key()))) {
            click("kit-first");
        }
        click("claim-first");
        if (hasKey("pay-first")) {
            click("pay-first");
        }
    }

    @ParameterizedTest
    @EnumSource(KitService.ClaimResult.class)
    void completeResultIsVisibleInBothLanguages(KitService.ClaimResult result) {
        var kit = kit("first");
        when(kits.getKit("first")).thenReturn(kit);
        server.getPluginManager().getPlugin("UltiTools").getConfig().set("language", "auto");
        var browser = new KitBrowserGui(ui, messages, player, kits, config, clock, 0);
        for (var locale : List.of(Locale.US, Locale.SIMPLIFIED_CHINESE)) {
            player.setLocale(locale);
            var reply = com.ultikits.plugins.kits.text.KitMessages.claimText(messages, kits, player, "first", kit, result);
            var body = result == KitService.ClaimResult.SUCCESS
                    ? List.of(reply, Text.of(messages.key("kits.claim.charged"), Arg.string("price", "10 Coins"))) : List.of(reply);
            var layout = (Layout<?>) browser.view(new KitBrowserGui.State(0, null, 0, false, body));
            var scope = TestLayout.scope(layout, locale, t -> messages.render(t, player));
            var lines = TestLayout.record(layout, scope).lines();
            var visible = lines.subList(1, lines.size()-1);
            assertThat(String.join("", visible)).as("%s %s", result, locale)
                    .isEqualTo(body.stream().map(scope::plain).collect(java.util.stream.Collectors.joining()));
            assertThat(visible).allSatisfy(line ->
                    assertThat(scope.width(Text.plain(line), FontSize.BODY, false)).isLessThanOrEqualTo(276));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void oversizedPurchaseHandlesCancelRepricingAndRepeatedClicks(boolean reprice) {
        var kit = kit("first");
        kit.setDisplayName("W".repeat(181));
        kit.setPrice(10);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.claimKit(player, "first")).thenReturn(KitService.ClaimResult.SUCCESS);
        open(0);
        click("kit-first");
        click("claim-first");
        assertThat(dialogs.layout(player)).isEmpty();
        var browser = new KitBrowserGui(ui, messages, player, kits, config, clock, 0);
        var offer = new KitBrowserGui.Offer("first", 10, "");
        var prompt = (Choice<?>) browser.view(new KitBrowserGui.State(0, offer, 0, true, List.of()));
        assertThat(messages.render(prompt.cancel(), player)).isEqualTo(Component.text("Leave"));
        assertThat(messages.render(prompt.options().getFirst().label(), player)).isEqualTo(Component.text("Cancel"));
        assertThat(dialogs.current(player).orElseThrow().body()).contains("W".repeat(181), "Price: 10.0");
        answer(false);
        verify(kits, never()).getRemainingCooldown(any(), any());
        verify(kits).loadClaims(player.getUniqueId());
        assertThat(hasKey("claim-first")).isTrue();
        verify(kits, never()).claimKit(any(), any());
        click("claim-first");
        if (reprice) kit.setPrice(20);
        dialogs.click(player, true);
        dialogs.click(player, true);
        advance();
        verify(kits, times(reprice ? 0 : 1)).claimKit(player, "first");
        if (reprice) new MessageAssertions(messages).assertMessage(player, messages.key("kits.claim.price_changed"));
    }

    @Test
    void longCustomTranslationsKeepPanelActions() {
        var custom = mock(Messages.class, org.mockito.AdditionalAnswers.delegatesTo(messages));
        org.mockito.Mockito.doAnswer(call -> {
            Text key = call.getArgument(0);
            return key instanceof Text.Translated ? Component.text("Very long translation ".repeat(32))
                    : messages.render(key, player);
        }).when(custom).render(any(Text.class), org.mockito.ArgumentMatchers.eq(player));
        var kit = kit("first");
        kit.setPrice(10);
        when(kits.getKit("first")).thenReturn(kit);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        var browser = new KitBrowserGui(ui, custom, player, kits, config, clock, 0);
        var offer = new KitBrowserGui.Offer("first", 10, "");
        var detail = new KitBrowserGui.State(0, offer, 0, false, List.of());
        java.util.function.Function<KitBrowserGui.State, List<String>> keys = state -> {
            var layout = (Layout<?>) browser.view(state);
            var scope = TestLayout.scope(layout, player.locale(), text -> custom.render(text, player));
            return TestLayout.record(layout, scope).targets().stream().filter(t -> t.clickable()).map(t -> t.key()).toList();
        };
        assertThat(keys.apply(KitBrowserGui.State.list(0))).contains("kit-first");
        assertThat(keys.apply(detail)).contains("back-first", "claim-first");
        assertThat(keys.apply(new KitBrowserGui.State(0, offer, 0, true, List.of()))).containsExactly("cancel-first", "pay-first");
        kit.setLevelRequired(30);
        assertThat(keys.apply(detail)).contains("back-first").doesNotContain("claim-first");
        var result = new KitBrowserGui.State(0, null, 0, false, List.of(Text.plain("result ".repeat(180))));
        assertThat(keys.apply(result)).contains("ack", "pager.NEXT");
        assertThat(keys.apply(browser.act(result, new KitBrowserGui.ResultPage(1)).orElseThrow())).contains("ack", "pager.PREVIOUS");
    }

    @Test
    void everyItemUsesAStaticSpriteOrVisibleArtwork() throws Exception {
        var names = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/kit-icons.txt"));
        var sprites = new java.util.HashSet<>(List.of(names.split("\\s+")));
        int checked = 0;
        for (Material item : Material.values()) {
            if (item.isLegacy() || !item.isItem() || item.isAir()) continue;
            var panel = new KitPanel<Object>(null, 24, 24);
            panel.slot(0, 0, item);
            var node = ((Node.Stack<?>) panel.canvas.build()).layers().getLast().child();
            if (node instanceof Node.Icon<?> icon) {
                var material = ((UiIcon.Item) icon.icon()).material();
                assertThat(sprites.contains(material.name().toLowerCase(Locale.ROOT))).as(item.name()).isTrue();
            } else {
                assertThat(((Node.Stack<?>) node).layers()).as(item.name()).hasSizeGreaterThan(1);
            }
            checked++;
        }
        assertThat(checked).isGreaterThan(1000);
    }

    @Test
    void singleKitAndOneMissingLevelUseSingular() {
        var kit = kit("first");
        kit.setLevelRequired(1);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        open(0);
        assertThat(lines()).contains("1 kit");
        click("kit-first");
        assertThat(lines()).contains("1 more level needed");
    }

    private boolean hasKey(String key) {
        return dialogs.layout(player).map(l -> l.targets().stream().anyMatch(t -> key.equals(t.key()))).orElse(false);
    }

    @Test
    void readyCardsAndLongPurchaseKeepTheirTargets() {
        config.setKitsPerPage(8);
        var all = IntStream.range(0, 9).mapToObj(i -> kit("kit" + i)).toList();
        all.forEach(k -> k.setDisplayName("W".repeat(16)));
        when(kits.getAvailableKits(player)).thenReturn(all);
        open(0);
        checkSize("ready", KitBrowserGui.State.list(0));
        assertThat(hasKey("kit-kit7")).isTrue();
        var selected = all.getFirst();
        selected.setPrice(10);
        selected.setDisplayName("W".repeat(100));
        click("pager.NEXT");
        click("pager.PREVIOUS");
        click("kit-kit0");
        click("claim-kit0");
        assertThat(String.join("", lines())).contains("W".repeat(100), "Price: 10.0");
        click("cancel-kit0");
        verify(kits, never()).claimKit(any(), any());
    }

    @Test
    void levelGaugeKeepsPreviewAvailableWithoutClaimTarget() {
        player.setLevel(12);
        var kit = kit("Champion");
        kit.setLevelRequired(30);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.readItems(kit)).thenReturn(new ItemStack[]{new ItemStack(Material.DIAMOND)});
        open(0);
        click("kit-Champion");
        checkSize("locked", new KitBrowserGui.State(0, new KitBrowserGui.Offer("Champion", 0, ""), 0, false, List.of()));
        assertThat(lines()).contains("Level 12", "12 / 30", "18 more levels needed");
        assertThat(hasKey("claim-Champion")).isFalse();
        click("pager.NEXT");
        assertThat(lines()).contains("1 × Diamond", "Level Required: 30");
        assertThat(hasKey("claim-Champion")).isFalse();
        verify(kits, never()).claimKit(any(), any());
    }

    private void checkSize(String page, KitBrowserGui.State state) {
        var browser = new KitBrowserGui(ui, messages, player, kits, config, clock, 0);
        var layout = (Layout<?>) browser.view(state);
        assertThat(layout.noTitle()).isTrue();
        assertThat(layout.theme()).isSameAs(Theme.DARK);
        var scope = TestLayout.scope(layout, player.locale(), t -> messages.render(t, player));
        var root = (Node.Stack<?>) ((UiComponent<?>) layout.root()).build(scope);
        assertThat(root.width()).isEqualTo(288);
        assertThat(root.height()).isLessThanOrEqualTo(162);
        int bytes = new com.google.gson.GsonBuilder()
                .registerTypeAdapter(Node.class, (com.google.gson.JsonSerializer<Node<?>>)
                        (node, type, context) -> context.serialize(node, node.getClass()))
                .create().toJson(root).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        System.out.println(page + " " + player.locale() + " layout JSON bytes " + bytes);
        assertThat(bytes).isBetween(2000, 120*1024-1);
    }

    private List<String> lines() {
        return dialogs.layout(player).orElseThrow().lines();
    }

    private static KitDefinition kit(String name) {
        var kit = new KitDefinition();
        kit.setName(name);
        kit.setDisplayName("&a" + name);
        return kit;
    }

    private void economy(boolean affordable) {
        Plugin vault = server.getPluginManager().getPlugin("Vault");
        if (vault == null) {
            vault = MockBukkit.createMockPlugin("Vault");
        }
        economy = mock(Economy.class);
        when(economy.has(any(OfflinePlayer.class), anyDouble())).thenReturn(affordable);
        when(economy.format(anyDouble())).thenReturn("100 Coins");
        server.getServicesManager().register(Economy.class, economy, vault, ServicePriority.Normal);
        EconomyUtils.reset();
    }

    private static final class BrowserClock extends Clock {
        private long now;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(now);
        }
    }
}
