package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.entity.KitClaimData;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.model.KitPrice;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.plugins.kits.text.KitMessages;
import com.ultikits.ultitools.abstracts.gui.declarative.core.BuildContext;
import com.ultikits.ultitools.abstracts.gui.declarative.core.Widget;
import com.ultikits.ultitools.abstracts.gui.declarative.engine.DeclarativeGui;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.Container;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.ItemDisplay;
import com.ultikits.ultitools.item.ItemSpec;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.utils.EconomyUtils;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class KitBrowserGui extends DeclarativeGui {
    private final UiService ui;
    private final Scheduler scheduler;
    private final Messages messages;
    private final KitService kitService;
    private final KitsConfig config;
    private final Clock clock;
    private final int page;
    private final Map<String, KitClaimData> claims;
    private Long lastClickTime;

    public KitBrowserGui(UiService ui, Scheduler scheduler, Messages messages, Player player,
                         KitService kitService, KitsConfig config, Clock clock, int page,
                         Map<String, KitClaimData> claims) {
        super(ui, scheduler, player, "kit_browser_" + page, Text.of(messages.key("kits.gui.title")), 6);
        this.ui = ui;
        this.scheduler = scheduler;
        this.messages = messages;
        this.kitService = kitService;
        this.config = config;
        this.clock = clock;
        this.page = page;
        this.claims = claims == null ? Map.of() : claims;
    }

    /**
     * Reads this player's claims once, off the player thread, then opens the list on the player's
     * thread. Level and balance are still read while the list is drawn. A claim still checks the
     * claim row again.
     */
    public static void openFor(UiService ui, Scheduler scheduler, Messages messages, Player player,
                               KitService kitService, KitsConfig config, Clock clock, int page) {
        UUID playerId = player.getUniqueId();
        scheduler.async().run(() -> {
            Map<String, KitClaimData> claims = kitService.claimSnapshot(playerId);
            scheduler.entity(player).run(() -> {
                if (!player.isOnline()) {
                    return;
                }
                if (!config.isEnabled()) {
                    messages.send(player, messages.key("kits.disabled"));
                    return;
                }
                new KitBrowserGui(ui, scheduler, messages, player, kitService, config, clock, page, claims).open();
            });
        });
    }

    @Override
    public Widget build(BuildContext context) {
        int kitsPerPage = config.getKitsPerPage();
        List<KitDefinition> available = kitService.getAvailableKits(viewer());
        int pages = Math.max(1, (int) Math.ceil((double) available.size() / kitsPerPage));
        int current = Math.clamp(page, 0, pages - 1);
        int start = current * kitsPerPage;
        int end = Math.min(start + kitsPerPage, available.size());
        var root = Container.builder();
        for (int index = start; index < end && index - start < 36; index++) {
            KitDefinition kit = available.get(index);
            double displayedPrice = kit.getPrice();
            root.child(ItemDisplay.builder(kitItem(kit)).slot(index - start)
                    .onClick(click -> claim(kit, displayedPrice, click.session())).build());
        }
        var glass = ItemSpec.builder(Material.BLACK_STAINED_GLASS_PANE).name(Text.plain(" ")).build();
        for (int slot = 36; slot < 45; slot++) {
            root.child(ItemDisplay.builder(glass).slot(slot).build());
        }
        if (current > 0) {
            root.child(ItemDisplay.builder(arrow("kits.gui.previous_page")).slot(45)
                    .onClick(click -> openPage(current - 1)).build());
        }
        var indicator = ItemSpec.builder(Material.PAPER)
                .name(label("kits.gui.page", Arg.number("page", current + 1), Arg.number("pages", pages))).build();
        root.child(ItemDisplay.builder(indicator).slot(49).build());
        if (current < pages - 1) {
            root.child(ItemDisplay.builder(arrow("kits.gui.next_page")).slot(53)
                    .onClick(click -> openPage(current + 1)).build());
        }
        return root.build();
    }

    private ItemSpec arrow(String key) {
        return ItemSpec.builder(Material.ARROW).name(label(key)).build();
    }

    private void openPage(int target) {
        scheduler.entity(viewer()).runLater(Duration.ofMillis(50), () -> {
            if (!config.isEnabled()) {
                messages.send(viewer(), messages.key("kits.disabled"));
                return;
            }
            viewer().closeInventory();
            openFor(ui, scheduler, messages, viewer(), kitService, config, clock, target);
        });
    }

    private ItemSpec kitItem(KitDefinition kit) {
        Material material = Material.matchMaterial(kit.getIcon().toUpperCase(Locale.ROOT));
        if (material == null) {
            material = Material.CHEST;
        }
        List<Text> lore = new ArrayList<>(KitMessages.description(messages, kit));
        if (!lore.isEmpty()) {
            lore.add(Text.plain(""));
        }
        lore.add(kit.isFree() ? label("kits.gui.free_price_line")
                : label("kits.gui.price_line", Arg.string("price", KitPrice.format(kit.getPrice()))));
        if (kit.hasLevelRequirement()) {
            lore.add(label("kits.gui.level_line", Arg.number("level", kit.getLevelRequired())));
        }
        lore.add(Text.plain(""));
        lore.add(label("kits.gui.status_line", Arg.text("status", status(kit))));

        Text name = KitMessages.name(messages, kit, true);
        var builder = ItemSpec.builder(material).lore(lore);
        if (material == Material.PLAYER_HEAD) {
            builder.data(DataComponentTypes.CUSTOM_NAME,
                    messages.render(name, viewer()).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        } else {
            builder.name(name);
        }
        return builder.build();
    }

    private Text status(KitDefinition kit) {
        if (kit.hasLevelRequirement() && viewer().getLevel() < kit.getLevelRequired()) {
            return label("kits.status.level_too_low");
        }
        if (!kit.isFree()) {
            if (!EconomyUtils.isAvailable()) {
                return label("kits.status.economy_unavailable");
            }
            if (!EconomyUtils.has(viewer(), kit.getPrice())) {
                return label("kits.status.insufficient_funds");
            }
        }
        KitClaimData claim = claims.get(kit.getName().toLowerCase(Locale.ROOT));
        long remaining = kitService.remainingCooldown(kit, claim);
        if (remaining < 0) {
            return label("kits.status.claimed");
        }
        if (remaining > 0) {
            return label("kits.gui.cooldown_status", Arg.component("remaining", kitService.formatCooldown(remaining, viewer())));
        }
        return label("kits.status.available");
    }

    private void claim(KitDefinition kit, double displayedPrice, GridSession session) {
        long now = clock.millis();
        if (lastClickTime != null && now - lastClickTime < config.getClickCooldownMs()) {
            return;
        }
        lastClickTime = now;
        KitDefinition current = kitService.getKit(kit.getName());
        if (config.isEnabled() && current != null && current.getPrice() != displayedPrice) {
            messages.send(viewer(), messages.key("kits.claim.price_changed"));
            session.close();
            return;
        }
        KitService.ClaimResult result = kitService.claimKit(viewer(), kit.getName());
        KitMessages.claim(messages, kitService, viewer(), kit.getName(), kit, result);
        if (result == KitService.ClaimResult.SUCCESS) {
            if (displayedPrice > 0 && EconomyUtils.isAvailable()) {
                messages.send(viewer(), messages.key("kits.claim.charged"), Arg.string("price", KitPrice.format(displayedPrice)));
            }
            session.close();
        }
    }

    private Text label(String key, Arg... arguments) {
        return Text.of(messages.key(key), arguments);
    }
}
