package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.service.KitService;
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
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.GridSlot;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.utils.EconomyUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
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
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@UltiToolsTest(value = UltiKits.class, config = @ConfigOverride(module = UltiKits.class,
        entity = KitsConfig.class, key = "kits_per_page", value = "7"))
class KitBrowserGuiTest {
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

    @ConfigureTestBeans
    static void controlClaimOutcomesAndWallClock(BeanOverrides beans) {
        beans.replace(UltiKits.class, KitService.class, mock(KitService.class));
        beans.replace(UltiKits.class, Clock.class, new BrowserClock());
    }

    @BeforeEach
    void setup(ServerMock server) {
        this.server = server;
        time = new TestTime(server);
        player = server.addPlayer();
        player.setLocale(Locale.US);
        var core = (JavaPlugin) server.getPluginManager().getPlugin("UltiTools");
        core.getConfig().set("language", "en");
        core.getConfig().set("fallback-language", "en");
        config.setEnabled(true);
        reset(kits);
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
        assertThat(pageLabel(session)).isEqualTo("Page " + page + "/" + pages);
        assertThat(session.current().item(GridSlot.ofIndex(45)).isPresent()).isEqualTo(page > 1);
        assertThat(session.current().item(GridSlot.ofIndex(53)).isPresent()).isEqualTo(page < pages);
        if (page > 1) {
            assertThat(plain(session.current().item(GridSlot.ofIndex(45)).orElseThrow().icon().name())).isEqualTo("Previous");
        }
        if (page < pages) {
            assertThat(plain(session.current().item(GridSlot.ofIndex(53)).orElseThrow().icon().name())).isEqualTo("Next");
        }
        assertThat(session.current().items().entrySet().stream().filter(entry -> entry.getKey().index() < 36)
                .map(entry -> plain(entry.getValue().icon().name())).toList())
                .containsExactlyElementsOf(catalogue.stream().skip((page - 1) * 7L).limit(7)
                        .map(KitDefinition::getName).toList());
        for (int slot = 36; slot < 45; slot++) {
            assertThat(player.getOpenInventory().getItem(slot).getType()).isEqualTo(Material.BLACK_STAINED_GLASS_PANE);
        }
    }

    @ParameterizedTest
    @CsvSource({"chest,CHEST", "diamond,DIAMOND", "NOT_A_REAL_ITEM,CHEST"})
    void kitIconResolvesMaterialAndRendersLegacyText(String configured, Material material) {
        var kit = kit("first");
        kit.setIcon(configured);
        kit.setDescription(List.of("&aFirst detail", "&7Second detail"));
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        var session = open(0);
        assertThat(player.getOpenInventory().getItem(0).getType()).isEqualTo(material);
        var icon = session.current().item(GridSlot.ofIndex(0)).orElseThrow().icon();
        assertThat(plain(icon.name())).isEqualTo("first");
        assertThat(icon.lore()).extracting(this::plain)
                .containsExactly("First detail", "Second detail", "", "Price: Free", "", "Status: Available");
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
        when(kits.remainingCooldown(eq(kit), any())).thenReturn(cooldown);
        when(kits.formatCooldown(cooldown, player)).thenReturn(Component.text("1s"));
        var icon = open(0).current().item(GridSlot.ofIndex(0)).orElseThrow().icon();
        var lore = icon.lore().stream().map(this::plain).toList();
        assertThat(lore).startsWith("Price: " + formattedPrice).endsWith("", "Status: " + status);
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
        when(kits.getAvailableKits(player)).thenReturn(List.of(displayed));
        open(0);

        var current = kit("first");
        current.setLevelRequired(15);
        when(kits.getKit("first")).thenReturn(current);
        when(kits.claimKit(player, "first")).thenReturn(KitService.ClaimResult.INSUFFICIENT_LEVEL);
        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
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
        when(kits.remainingCooldown(eq(displayed), any())).thenReturn(10000L);
        when(kits.formatCooldown(10000L, player)).thenReturn(Component.text("10s"));
        open(0);

        var current = kit("first");
        current.setReBuyable(true);
        current.setCooldown(90);
        when(kits.getKit("first")).thenReturn(current);
        when(kits.claimKit(player, "first")).thenReturn(KitService.ClaimResult.ON_COOLDOWN);
        when(kits.getRemainingCooldown(player, current)).thenReturn(40000L);
        when(kits.formatCooldown(40000L, player)).thenReturn(Component.text("40s"));
        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);

        new MessageAssertions(messages).assertMessage(player, messages.key("kits.claim.on_cooldown"),
                Arg.component("remaining", Component.text("40s")));
    }

    @ParameterizedTest
    @EnumSource(KitService.ClaimResult.class)
    void claimsExactlyOnceAndRendersEveryOutcome(KitService.ClaimResult result) {
        var kit = kit("first");
        kit.setLevelRequired(15);
        when(kits.getKit("first")).thenReturn(kit);
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.claimKit(player, kit.getName())).thenReturn(result);
        var session = open(0);
        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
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
        assertThat(session.current().item(GridSlot.ofIndex(0)).orElseThrow().icon().lore())
                .extracting(this::plain).contains("Price: " + label);

        var current = kit("first");
        current.setPrice(updated);
        when(kits.getKit("first")).thenReturn(current);
        when(kits.getAvailableKits(player)).thenReturn(List.of(current));
        when(kits.claimKit(player, "first")).thenReturn(KitService.ClaimResult.SUCCESS);
        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);
        verify(kits, never()).claimKit(player, "first");
        var assertion = new MessageAssertions(messages);
        assertion.assertMessage(player, messages.key("kits.claim.price_changed"));
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(session.isOpen()).isFalse();

        open(0);
        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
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
        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);
        var assertion = new MessageAssertions(messages);
        assertion.assertMessage(player, messages.key("kits.claim.success"), Arg.text("kit", Text.literal(Component.text("first"))));
        if (vault) {
            assertion.assertMessage(player, messages.key("kits.claim.charged"), Arg.string("price", "100 Coins"));
        }
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(session.isOpen()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"50,49", "200,199", "5000,4999"})
    void debounceReadsLiveConfigAndIncludesTheBoundary(int cooldown, long stillBlocked) {
        var kit = kit("first");
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.claimKit(player, kit.getName())).thenReturn(KitService.ClaimResult.SYSTEM_DISABLED);
        open(0);
        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(3);
        new MessageAssertions(messages).assertMessage(player, messages.key("kits.disabled"));
        config.setClickCooldownMs(cooldown);
        ((BrowserClock) clock).now = stillBlocked;
        click(0, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(3);
        verify(kits, times(1)).claimKit(player, kit.getName());
        assertThat(player.nextComponentMessage()).isNull();
        ((BrowserClock) clock).now = cooldown;
        click(0, ClickType.RIGHT, InventoryAction.PICKUP_HALF);
        time.advanceTicks(3);
        verify(kits, times(2)).claimKit(player, kit.getName());
        new MessageAssertions(messages).assertMessage(player, messages.key("kits.disabled"));
        config.setClickCooldownMs(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"on", "before-click", "after-click"})
    void pageTurnRechecksTheSwitchWhenItRuns(String setting) {
        when(kits.getAvailableKits(player)).thenReturn(IntStream.range(0, 15).mapToObj(index -> kit("kit" + index)).toList());
        var session = open(0);
        if (setting.equals("before-click")) {
            config.setEnabled(false);
        }
        click(53, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        if (setting.equals("after-click")) {
            config.setEnabled(false);
        }
        advancePastAsyncOpen();
        if (setting.equals("on")) {
            assertThat(session.isOpen()).isFalse();
            assertThat(player.getOpenInventory().getItem(45).getType()).isEqualTo(Material.ARROW);
        } else {
            assertThat(session.isOpen()).isTrue();
            new MessageAssertions(messages).assertMessage(player, messages.key("kits.disabled"));
        }
    }

    @Test
    void frameworkSuppressesDoubleClickAndBottomTransfersWithoutClaiming() {
        var kit = kit("first");
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        var session = open(0);
        var before = player.getOpenInventory().getItem(0).clone();
        assertThat(click(0, ClickType.DOUBLE_CLICK, InventoryAction.COLLECT_TO_CURSOR).isCancelled()).isTrue();
        assertThat(click(54, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY).isCancelled()).isTrue();
        time.advanceTicks(3);
        assertThat(player.getOpenInventory().getItem(0)).isEqualTo(before);
        assertThat(session.isOpen()).isTrue();
        assertThat(player.nextComponentMessage()).isNull();
        verify(kits).getAvailableKits(player);
        verify(kits).remainingCooldown(eq(kit), any());
        verify(kits, never()).getRemainingCooldown(player, kit);
        verify(kits, never()).claimKit(any(), any());
    }

    @ParameterizedTest
    @CsvSource({"SWAP_OFFHAND,HOTBAR_SWAP", "MIDDLE,CLONE_STACK", "DROP,DROP_ONE_SLOT"})
    void frameworkReportsKnownIconGesturesWithoutMovingTheIcon(ClickType type, InventoryAction action) {
        var kit = kit("first");
        when(kits.getAvailableKits(player)).thenReturn(List.of(kit));
        when(kits.claimKit(player, kit.getName())).thenReturn(KitService.ClaimResult.SYSTEM_DISABLED);
        open(0);
        var before = player.getOpenInventory().getItem(0).clone();

        assertThat(click(0, type, action).isCancelled()).isTrue();
        time.advanceTicks(3);

        assertThat(player.getOpenInventory().getItem(0)).isEqualTo(before);
        verify(kits).claimKit(player, kit.getName());
        new MessageAssertions(messages).assertMessage(player, messages.key("kits.disabled"));
    }

    @Test
    void pageSizeUsesTheDeclaredDefaultThenReReadsLiveConfig() {
        var defaults = new KitsConfig("config/config.yml");
        assertThat(defaults.getKitsPerPage()).isEqualTo(28);
        when(kits.getAvailableKits(player)).thenReturn(IntStream.range(0, 30).mapToObj(index -> kit("kit" + index)).toList());
        config.setKitsPerPage(defaults.getKitsPerPage());
        var browser = open(0);
        assertThat(pageLabel(browser)).isEqualTo("Page 1/2");
        assertThat(browser.current().item(GridSlot.ofIndex(27))).isPresent();
        assertThat(browser.current().item(GridSlot.ofIndex(28))).isEmpty();
        browser.close();
        config.setKitsPerPage(10);

        try {
            var reopened = open(1);
            assertThat(pageLabel(reopened)).isEqualTo("Page 2/3");
            assertThat(plain(reopened.current().item(GridSlot.ofIndex(0)).orElseThrow().icon().name())).isEqualTo("kit10");
            assertThat(reopened.current().item(GridSlot.ofIndex(9))).isPresent();
            assertThat(reopened.current().item(GridSlot.ofIndex(10))).isEmpty();
        } finally {
            config.setKitsPerPage(7);
        }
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
        click(0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        time.advanceTicks(4);

        assertThat(browser.isOpen()).isFalse();
        assertThat(player.getOpenInventory().getTopInventory()).isSameAs(rewardInventory);
        verify(kits).claimKit(player, kit.getName());
    }

    /**
     * MockBukkit runs async tasks on a pool and {@code performTicks} does not wait for them.
     * {@code waitAsyncTasksFinished} keeps ticking while any task is still scheduled, and this
     * server always has one, so the list is given a few ticks and a short pause instead.
     */
    private void advancePastAsyncOpen() {
        for (int i = 0; i < 8; i++) {
            time.advanceTicks(1);
            try {
                Thread.sleep(25);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError(interrupted);
            }
        }
    }

    private GridSession open(int page) {
        var session = new KitBrowserGui(ui, scheduler, messages, player, kits, config, clock, page, Map.of()).open();
        time.advanceTicks(1);
        assertThat(session.isOpen()).isTrue();
        return session;
    }

    @Test
    void openingTheListReadsClaimsOnceAndDoesNotQueryEachKit() {
        var first = kit("first");
        var second = kit("second");
        when(kits.getAvailableKits(player)).thenReturn(List.of(first, second));
        when(kits.claimSnapshot(player.getUniqueId())).thenReturn(Map.of());

        KitBrowserGui.openFor(ui, scheduler, messages, player, kits, config, clock, 0);
        advancePastAsyncOpen();

        verify(kits).claimSnapshot(player.getUniqueId());
        verify(kits, never()).getRemainingCooldown(any(), any());
        assertThat(player.getOpenInventory().getItem(0).getType()).isEqualTo(Material.CHEST);
        assertThat(player.getOpenInventory().getItem(1).getType()).isEqualTo(Material.CHEST);
    }

    private InventoryClickEvent click(int slot, ClickType type, InventoryAction action) {
        var event = new InventoryClickEvent(player.getOpenInventory(), InventoryType.SlotType.CONTAINER, slot, type, action);
        server.getPluginManager().callEvent(event);
        return event;
    }

    private String pageLabel(GridSession session) {
        return plain(session.current().item(GridSlot.ofIndex(49)).orElseThrow().icon().name());
    }

    private String plain(Text text) {
        return PlainTextComponentSerializer.plainText().serialize(messages.render(text, player));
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
