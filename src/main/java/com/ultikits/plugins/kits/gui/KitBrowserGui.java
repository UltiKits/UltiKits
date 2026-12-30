package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.model.KitPrice;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.plugins.kits.text.KitMessages;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.*;
import com.ultikits.ultitools.ui.layout.*;
import com.ultikits.ultitools.utils.EconomyUtils;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.ultikits.ultitools.ui.layout.Node.*;

public final class KitBrowserGui {
    private final UiService ui;
    private final Messages messages;
    private final Player player;
    private final UUID world;
    private final KitService kitService;
    private final KitsConfig config;
    private final Clock clock;
    private final int page;
    private Long lastClickTime;

    public KitBrowserGui(UiService ui, Messages messages, Player player, KitService kitService,
                         KitsConfig config, Clock clock, int page) {
        this.ui = ui;
        this.messages = messages;
        this.player = player;
        this.world = player.getWorld().getUID();
        this.kitService = kitService;
        this.config = config;
        this.clock = clock;
        this.page = page;
    }

    record Offer(String id, double price, String items) {}
    record Browse(int index) {}
    record Details(int index, Offer offer, int part) {}
    record Claim(Offer offer) {}
    record State(int index, Offer offer, int part, boolean confirming, List<Text> feedback) {
        static State list(int index) { return new State(index, null, 0, false, List.of()); }
    }

    public UiSession<Ack> open() {
        return UiPage.of(State.list(page)).<Object>view(this::view).on(this::act).show(ui, player);
    }

    UiIntent<?> view(State state) {
        if (!state.feedback.isEmpty()) {
            return Notice.builder(label("kits.gui.title")).body(state.feedback).build();
        }
        if (state.offer == null) return list(state.index);
        KitDefinition kit = kitService.getKit(state.offer.id);
        if (kit == null) return Notice.builder(label("kits.gui.title"))
                .addBody(label("kits.kit.not_found", Arg.string("kit", state.offer.id))).build();
        if (state.confirming) {
            return Confirm.builder(label("kits.gui.confirm")).addBody(KitMessages.name(messages, kit, false))
                    .addBody(price(state.offer)).yesTone(Tone.DANGER).build();
        }
        return detail(state, kit);
    }

    Optional<State> act(State state, Object action) {
        if (!player.isOnline() || player.isDead() || !world.equals(player.getWorld().getUID())) return UiPage.end();
        if (!config.isEnabled()) return refuse(label("kits.disabled"));
        if (!player.hasPermission("ultikits.kits.use")) return refuse(label("kits.claim.no_permission"));
        if (action instanceof Browse(int index)) return UiPage.next(State.list(index));
        if (action == Ack.ACK && state.offer == null) return UiPage.end();
        Offer offer = action instanceof Details details ? details.offer : state.offer;
        if (offer == null) return UiPage.end();
        KitDefinition kit = kitService.getKit(offer.id);
        if (kit == null) return refuse(label("kits.kit.not_found", Arg.string("kit", offer.id)));
        if (kit.hasPermission() && !player.hasPermission(kit.getPermission())) return refuse(label("kits.claim.no_permission"));
        if (kit.getPrice() != offer.price) return refuse(label("kits.claim.price_changed"));
        if (!java.util.Objects.equals(kit.getItems(), offer.items)) return refuse(label("kits.gui.changed"));
        if (action instanceof Details(int index, Offer selected, int part)) {
            return UiPage.next(new State(index, selected, part, false, List.of()));
        }
        if (action == Ack.ACK || Boolean.FALSE.equals(action)) {
            return UiPage.next(new State(state.index, offer, state.part, false, List.of()));
        }
        if (state.confirming) {
            if (!Boolean.TRUE.equals(action)) return UiPage.end();
        } else {
            if (!(action instanceof Claim claim) || !claim.offer.equals(offer)) return UiPage.end();
            if (offer.price > 0) return UiPage.next(new State(state.index, offer, state.part, true, List.of()));
        }
        return claim(state, kit);
    }

    private Optional<State> refuse(Text reason) {
        messages.send(player, reason);
        return UiPage.end();
    }

    private Optional<State> claim(State state, KitDefinition kit) {
        long now = clock.millis();
        if (lastClickTime != null && now - lastClickTime < config.getClickCooldownMs()) {
            return UiPage.next(new State(state.index, state.offer, state.part, false, List.of()));
        }
        lastClickTime = now;
        var result = kitService.claimKit(player, state.offer.id);
        var reply = KitMessages.claimText(messages, kitService, player, state.offer.id, kit, result);
        messages.send(player, reply);
        boolean success = result == KitService.ClaimResult.SUCCESS;
        List<Text> feedback = List.of(reply);
        if (success && state.offer.price > 0 && EconomyUtils.isAvailable()) {
            var receipt = label("kits.claim.charged", Arg.string("price", KitPrice.format(state.offer.price)));
            messages.send(player, receipt);
            feedback = List.of(reply, receipt);
        }
        return UiPage.next(new State(state.index, success ? null : state.offer, state.part, false, feedback));
    }

    private Layout<Object> list(int requested) {
        int size = Math.min(8, config.getKitsPerPage());
        var kits = kitService.getAvailableKits(player);
        int pages = Math.max(1, Math.ceilDiv(kits.size(), size));
        int index = Math.clamp(requested, 0, pages - 1);
        Text title = label("kits.gui.title");
        Text intro = label("kits.gui.choose", Arg.number("count", kits.size()));
        var layout = Layout.<Object>builder(title);
        if (kits.isEmpty()) return layout.root(EmptyState.<Object>builder(label("kits.gui.empty")).build()).build();
        var plain = Choice.<Object>builder(title).addBody(intro).addBody(counter(index, pages));
        var cards = new ArrayList<Node<Object>>();
        for (var kit : kits.subList(index * size, Math.min(kits.size(), (index + 1) * size))) {
            var offer = new Offer(kit.getName(), kit.getPrice(), kit.getItems());
            var action = new Details(index, offer, 0);
            var name = KitMessages.name(messages, kit, false);
            var status = status(kit);
            var summary = label("kits.gui.summary", Arg.text("kit", name), Arg.text("price", price(offer)),
                    Arg.text("status", status));
            plain.option(action, summary);
            Material icon = material(kit.getIcon());
            Node<Object> card = row(2, icon(UiIcon.item(icon), 16),
                    fill(column(0, line(name), Badge.of(status))));
            cards.add(target(summary, (Object) action, card).key("kit-" + offer.id).hint(summary));
        }
        if (index > 0) plain.option(new Browse(index - 1), label("kits.gui.previous_page"));
        if (index + 1 < pages) plain.option(new Browse(index + 1), label("kits.gui.next_page"));
        return layout.root(column(2, line(intro), grid(2, 2, cards)))
                .footer(Controls.pages(index + 1, pages, n -> new Browse(n - 1))).fallback(plain.build()).build();
    }

    static Material material(String configured) {
        Material icon = Material.matchMaterial(configured);
        return icon == null || !icon.isItem() || icon.isAir() ? Material.CHEST : icon;
    }

    private record Entry(Text text, Material icon) {}

    private Layout<Object> detail(State state, KitDefinition kit) {
        var rows = new ArrayList<Entry>();
        if (kit.hasLevelRequirement()) rows.add(new Entry(label("kits.gui.level_line", Arg.number("level", kit.getLevelRequired())), null));
        if (kit.hasPermission()) rows.add(new Entry(label("kits.gui.permission", Arg.string("permission", kit.getPermission())), null));
        rows.add(new Entry(kit.isOneTime() ? label("kits.gui.once")
                : label("kits.gui.duration", Arg.number("seconds", kit.getCooldown())), null));
        KitMessages.description(messages, kit).forEach(t -> rows.add(new Entry(t, null)));
        ItemStack[] items = kitService.readItems(kit);
        int before = rows.size();
        if (items != null) for (var item : items) {
            if (item == null || item.getType().isAir()) continue;
            var meta = item.getItemMeta();
            Component name = meta != null && meta.hasDisplayName() ? meta.displayName()
                    : Component.text(item.getType().getKey().getKey());
            rows.add(new Entry(label("kits.gui.stack", Arg.component("item", name),
                    Arg.number("amount", item.getAmount())), item.getType()));
        }
        if (rows.size() == before) rows.add(new Entry(label("kits.gui.no_items"), null));
        int pages = Math.ceilDiv(rows.size(), 4);
        int part = Math.clamp(state.part, 0, pages - 1);
        Text title = label("kits.gui.title");
        var plain = Choice.<Object>builder(title);
        var body = new ArrayList<Node<Object>>();
        for (Text t : List.of(KitMessages.name(messages, kit, false), price(state.offer),
                label("kits.gui.status_line", Arg.text("status", status(kit))))) {
            plain.addBody(t);
            body.add(hover(t, t, line(t)));
        }
        for (var entry : rows.subList(part * 4, Math.min(rows.size(), part * 4 + 4))) {
            plain.addBody(entry.text);
            Node<Object> content = line(entry.text);
            if (entry.icon != null) content = row(2, icon(UiIcon.item(entry.icon), 8), fill(content));
            body.add(hover(entry.text, entry.text, content));
        }
        var back = new Browse(state.index);
        var claim = new Claim(state.offer);
        var backText = label("kits.gui.back");
        var claimText = label("kits.gui.claim");
        plain.option(back, backText);
        if (pages > 1) {
            plain.addBody(counter(part, pages));
            if (part > 0) plain.option(new Details(state.index, state.offer, part - 1), label("kits.gui.previous_page"));
            if (part + 1 < pages) plain.option(new Details(state.index, state.offer, part + 1), label("kits.gui.next_page"));
            body.add(Controls.<Object>pages(part + 1, pages, n -> new Details(state.index, state.offer, n - 1))
                    .key("contents-" + state.offer.id));
        }
        plain.option(claim, claimText);
        return Layout.<Object>builder(title).root(column(1, body)).footer(grid(2, 4,
                Controls.<Object>button(backText, back).key("back-" + state.offer.id),
                Controls.<Object>button(claimText, claim, Tone.SUCCESS).key("claim-" + state.offer.id)))
                .fallback(plain.build()).build();
    }

    private Node<Object> line(Text text) {
        return Node.text(text).size(FontSize.SMALL).overflow(Node.Overflow.ELLIPSIS);
    }

    private Text counter(int index, int pages) {
        return label("kits.gui.page", Arg.number("page", index + 1), Arg.number("pages", pages));
    }

    private Text price(Offer offer) {
        return offer.price <= 0 ? label("kits.gui.free_price_line")
                : label("kits.gui.price_line", Arg.string("price", KitPrice.format(offer.price)));
    }

    private Text status(KitDefinition kit) {
        if (kit.hasLevelRequirement() && player.getLevel() < kit.getLevelRequired()) {
            return label("kits.status.level_too_low");
        }
        if (!kit.isFree()) {
            if (!EconomyUtils.isAvailable()) {
                return label("kits.status.economy_unavailable");
            }
            if (!EconomyUtils.has(player, kit.getPrice())) {
                return label("kits.status.insufficient_funds");
            }
        }
        long remaining = kitService.getRemainingCooldown(player, kit);
        if (remaining < 0) {
            return label("kits.status.claimed");
        }
        if (remaining > 0) {
            return label("kits.gui.cooldown_status", Arg.component("remaining", kitService.formatCooldown(remaining, player)));
        }
        return label("kits.status.available");
    }

    private Text label(String key, Arg... arguments) {
        return Text.of(messages.key(key), arguments);
    }
}
