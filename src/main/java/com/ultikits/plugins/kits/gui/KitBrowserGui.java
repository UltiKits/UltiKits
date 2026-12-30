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
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.PotionMeta;
import java.text.BreakIterator;
import java.util.Locale;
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
            return Notice.builder(clean(label("kits.gui.title"))).theme(Theme.DARK).body(state.feedback.stream().map(this::clean).toList()).build();
        }
        if (state.offer == null) return list(state.index);
        KitDefinition kit = kitService.getKit(state.offer.id);
        if (kit == null) return Notice.builder(clean(label("kits.gui.title"))).theme(Theme.DARK)
                .addBody(clean(label("kits.kit.not_found", Arg.string("kit", state.offer.id)))).build();
        if (state.confirming) {
            return Confirm.builder(clean(label("kits.gui.confirm"))).theme(Theme.DARK)
                    .addBody(clean(KitMessages.name(messages, kit, false)))
                    .addBody(clean(price(state.offer))).yesTone(Tone.DANGER).build();
        }
        return detail(state, kit);
    }

    Optional<State> act(State state, Object action) {
        if (!player.isOnline()) return UiPage.end();
        if (player.isDead() || !world.equals(player.getWorld().getUID())) return refuse(label("kits.gui.interrupted"));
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
        Text title = clean(label("kits.gui.title"));
        Text intro = label("kits.gui.choose", Arg.number("count", kits.size()));
        var layout = Layout.<Object>builder(title).theme(Theme.DARK);
        if (kits.isEmpty()) return layout.root(EmptyState.<Object>builder(clean(label("kits.gui.empty"))).build()).build();
        var plain = Choice.<Object>builder(title).theme(Theme.DARK).addBody(intro);
        if (pages > 1) plain.addBody(counter(index, pages));
        var cards = new ArrayList<Node<Object>>();
        for (var kit : kits.subList(index * size, Math.min(kits.size(), (index + 1) * size))) {
            var offer = new Offer(kit.getName(), kit.getPrice(), kit.getItems());
            var action = new Details(index, offer, 0);
            var name = KitMessages.name(messages, kit, false);
            var status = status(kit);
            var summary = label("kits.gui.summary", Arg.text("kit", name), Arg.text("price", price(offer)),
                    Arg.text("status", status.text));
            plain.option(action, summary);
            Material icon = material(kit.getIcon());
            var style = Style.builder().padding(1).fill(Theme.DARK.surface()).border(Theme.DARK.border()).build();
            Node<Object> card = box(style, row(2, icon(UiIcon.item(icon), 16),
                    fill(column(0, line(name), Badge.of(clean(status.text), status.tone)))));
            cards.add(target(clean(summary), (Object) action, card).key("kit-" + offer.id).hint(hint(summary)));
        }
        if (index > 0) plain.option(new Browse(index - 1), label("kits.gui.previous_page"));
        if (index + 1 < pages) plain.option(new Browse(index + 1), label("kits.gui.next_page"));
        if (pages > 1) layout.footer(Controls.pages(index + 1, pages, n -> new Browse(n - 1)));
        return layout.root(column(2, line(intro), grid(2, 2, cards))).fallback(plain.build()).build();
    }

    static Material material(String configured) {
        Material icon = Material.matchMaterial(configured);
        if (icon == null || !icon.isItem() || icon.isAir()) return Material.BUNDLE;
        return switch (icon) {
            case CHEST -> Material.BUNDLE;
            case GRASS_BLOCK -> Material.OAK_SAPLING;
            default -> icon;
        };
    }

    private record Entry(Text text, Material icon, Text original) {
        Entry(Text text, Material icon) { this(text, icon, text); }
    }

    private static String readable(String key) {
        return java.util.Arrays.stream(key.split("_")).filter(word -> !word.isEmpty())
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(java.util.stream.Collectors.joining(" "));
    }

    private Entry stack(ItemStack item) {
        var meta = item.getItemMeta();
        var type = item.getType();
        boolean custom = meta != null && meta.hasDisplayName();
        Component nativeName = custom ? meta.displayName() : Component.translatable(type);
        Component panel = custom ? nativeName : Component.text(readable(type.getKey().getKey()));
        var details = new ArrayList<String>();
        if (meta instanceof EnchantmentStorageMeta book) {
            book.getStoredEnchants().forEach((e, level) -> details.add(readable(e.getKey().getKey()) + " " + level));
        } else if (meta instanceof PotionMeta potion) {
            var base = potion.getBasePotionType();
            if (base != null) details.add(readable(base.getKey().getKey()));
            potion.getCustomEffects().forEach(effect -> details.add(readable(effect.getType().getKey().getKey())
                    + " " + (effect.getAmplifier() + 1)));
        }
        String suffix = details.isEmpty() ? "" : " (" + String.join(", ", details) + ")";
        var count = Arg.number("amount", item.getAmount());
        return new Entry(label("kits.gui.stack", Arg.component("item", panel.append(Component.text(suffix))), count),
                material(type.name()), label("kits.gui.stack", Arg.component("item", nativeName.append(Component.text(suffix))), count));
    }

    private void description(List<Entry> rows, Text original) {
        String value = plain(original);
        var breaks = BreakIterator.getLineInstance(player.locale());
        breaks.setText(value);
        int start = 0, width = 0;
        for (int from = breaks.first(), end = breaks.next(); end != BreakIterator.DONE; from = end, end = breaks.next()) {
            int token = value.substring(from, end).codePoints().map(c -> c < 128 ? 7 : 9).sum();
            if (width > 0 && width + token > 270) {
                rows.add(new Entry(Text.plain(value.substring(start, from).stripTrailing()), null, original));
                start = from;
                width = 0;
            }
            width += token;
        }
        rows.add(new Entry(Text.plain(value.substring(start)), null, original));
    }

    private Layout<Object> detail(State state, KitDefinition kit) {
        var rows = new ArrayList<Entry>();
        if (kit.hasLevelRequirement()) rows.add(new Entry(label("kits.gui.level_line", Arg.number("level", kit.getLevelRequired())), null));
        if (kit.hasPermission()) rows.add(new Entry(label("kits.gui.permission", Arg.string("permission", kit.getPermission())), null));
        rows.add(new Entry(kit.isOneTime() ? label("kits.gui.once")
                : label("kits.gui.duration", Arg.number("seconds", kit.getCooldown())), null));
        KitMessages.description(messages, kit).forEach(t -> description(rows, t));
        ItemStack[] items = kitService.readItems(kit);
        int before = rows.size();
        if (items != null) for (var item : items) {
            if (item == null || item.getType().isAir()) continue;
            rows.add(stack(item));
        }
        if (rows.size() == before) rows.add(new Entry(label("kits.gui.no_items"), null));
        int pages = Math.ceilDiv(rows.size(), 4);
        int part = Math.clamp(state.part, 0, pages - 1);
        Text title = clean(label("kits.gui.title"));
        var plain = Choice.<Object>builder(title).theme(Theme.DARK);
        var body = new ArrayList<Node<Object>>();
        for (Text t : List.of(KitMessages.name(messages, kit, false), price(state.offer),
                label("kits.gui.status_line", Arg.text("status", status(kit).text)))) {
            plain.addBody(t);
            body.add(hover(clean(t), hint(t), line(t)));
        }
        Text previous = null;
        for (var entry : rows.subList(part * 4, Math.min(rows.size(), part * 4 + 4))) {
            if (previous != entry.original) plain.addBody(entry.original);
            previous = entry.original;
            Node<Object> content = line(entry.text);
            if (entry.icon != null) content = row(2, icon(UiIcon.item(entry.icon), 8), fill(content));
            body.add(hover(clean(entry.text), hint(entry.original), content));
        }
        var back = new Browse(state.index);
        var claim = new Claim(state.offer);
        var backText = clean(label("kits.gui.back"));
        var claimText = clean(label("kits.gui.claim"));
        plain.option(back, backText);
        if (pages > 1) {
            plain.addBody(counter(part, pages));
            if (part > 0) plain.option(new Details(state.index, state.offer, part - 1), label("kits.gui.previous_page"));
            if (part + 1 < pages) plain.option(new Details(state.index, state.offer, part + 1), label("kits.gui.next_page"));
            body.add(Controls.<Object>pages(part + 1, pages, n -> new Details(state.index, state.offer, n - 1))
                    .key("contents-" + state.offer.id));
        }
        plain.option(claim, claimText);
        return Layout.<Object>builder(title).theme(Theme.DARK).root(column(1, body)).footer(grid(2, 4,
                Controls.<Object>button(backText, back).key("back-" + state.offer.id),
                Controls.<Object>button(claimText, claim, Tone.SUCCESS).key("claim-" + state.offer.id)))
                .fallback(plain.build()).build();
    }

    // The packed renderer checks decorations on hover text too. Keep colors and native translations.
    private Text hint(Text text) {
        return Text.literal(safeHint(messages.render(text, player)));
    }

    private static Component safeHint(Component value) {
        return value.decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.UNDERLINED, false)
                .decoration(TextDecoration.STRIKETHROUGH, false)
                .children(value.children().stream().map(KitBrowserGui::safeHint).toList());
    }

    private String plain(Text text) {
        return PlainTextComponentSerializer.plainText().serialize(messages.render(text, player)).replaceAll("\\R", " ");
    }

    private Text clean(Text text) {
        return Text.plain(plain(text));
    }

    private Node<Object> line(Text text) {
        return Node.text(clean(text)).size(FontSize.SMALL).overflow(Node.Overflow.ELLIPSIS);
    }

    private Text counter(int index, int pages) {
        return label("kits.gui.page", Arg.number("page", index + 1), Arg.number("pages", pages));
    }

    private Text price(Offer offer) {
        return offer.price <= 0 ? label("kits.gui.free_price_line")
                : label("kits.gui.price_line", Arg.string("price", KitPrice.format(offer.price)));
    }

    private record Status(Text text, Tone tone) {}

    private Status status(KitDefinition kit) {
        if (kit.hasLevelRequirement() && player.getLevel() < kit.getLevelRequired()) {
            return new Status(label("kits.status.level_too_low"), Tone.DANGER);
        }
        if (!kit.isFree()) {
            if (!EconomyUtils.isAvailable()) {
                return new Status(label("kits.status.economy_unavailable"), Tone.DANGER);
            }
            if (!EconomyUtils.has(player, kit.getPrice())) {
                return new Status(label("kits.status.insufficient_funds"), Tone.DANGER);
            }
        }
        long remaining = kitService.getRemainingCooldown(player, kit);
        if (remaining < 0) {
            return new Status(label("kits.status.claimed"), Tone.DANGER);
        }
        if (remaining > 0) {
            return new Status(label("kits.gui.cooldown_status",
                    Arg.component("remaining", kitService.formatCooldown(remaining, player))), Tone.WARNING);
        }
        return new Status(label("kits.status.available"), Tone.SUCCESS);
    }

    private Text label(String key, Arg... arguments) {
        return Text.of(messages.key(key), arguments);
    }
}
