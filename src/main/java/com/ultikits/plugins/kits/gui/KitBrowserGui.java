package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.model.KitPrice;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.plugins.kits.service.ClaimSnapshot;
import com.ultikits.ultitools.scheduling.Scheduler;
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
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;

import static com.ultikits.ultitools.ui.layout.FontSize.*;
import static com.ultikits.plugins.kits.gui.KitPanel.*;

public final class KitBrowserGui {
    private static final ConcurrentHashMap<UUID, Object> PENDING_OPENS = new ConcurrentHashMap<>();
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
    record ResultPage(int page) {}
    record State(int index, Offer offer, int part, boolean confirming, List<Text> feedback, int resultPage,
                 ClaimSnapshot claims) {
        State(int index, Offer offer, int part, boolean confirming, List<Text> feedback) {
            this(index, offer, part, confirming, feedback, 0, new ClaimSnapshot(List.of()));
        }
        static State list(int index) { return new State(index, null, 0, false, List.of()); }
        State withClaims(ClaimSnapshot updated) {
            return new State(index, offer, part, confirming, feedback, resultPage, updated);
        }
    }

    public CompletionStage<Optional<UiSession<Ack>>> open(Scheduler scheduler) {
        return load(scheduler, true, claims -> UiPage.of(State.list(page).withClaims(claims))
                .<Object>view(this::view).onAsync((state, action) -> navigate(scheduler, state, action))
                .show(ui, player));
    }

    private <T> CompletionStage<Optional<T>> load(Scheduler scheduler, boolean opening, Function<ClaimSnapshot, T> display) {
        UUID id = player.getUniqueId();
        KitService service = kitService;
        var entity = scheduler.entity(player);
        var result = new CompletableFuture<Optional<T>>();
        var read = scheduler.async().supply(() -> service.loadClaims(id));
        Object request = new Object();
        if (opening) {
            PENDING_OPENS.put(id, request);
            result.whenComplete((value, failure) -> PENDING_OPENS.remove(id, request));
        }
        read.whenComplete((claims, error) -> {
            if (error instanceof CancellationException) {
                result.complete(Optional.empty());
                return;
            }
            if (error != null) System.getLogger(KitBrowserGui.class.getName())
                    .log(System.Logger.Level.ERROR, "Could not load kit claims", error);
            // A retired entity can drop an Executor callback without completing the page action.
            entity.runOrElse(() -> {
                try {
                    result.complete(opening && PENDING_OPENS.get(id) != request
                            ? Optional.empty() : showIfEligible(claims, error, display));
                } catch (RuntimeException failure) {
                    result.completeExceptionally(failure);
                }
            }, reason -> result.complete(Optional.empty()));
        });
        return result;
    }

    private <T> Optional<T> showIfEligible(ClaimSnapshot claims, Throwable error, Function<ClaimSnapshot, T> display) {
        if (!player.isOnline() || player.isDead() || !world.equals(player.getWorld().getUID())
                || !config.isEnabled() || !player.hasPermission("ultikits.kits.use")) return Optional.empty();
        if (error != null) {
            messages.send(player, label("kits.gui.load_failed"));
            return Optional.empty();
        }
        return Optional.of(display.apply(claims));
    }

    CompletionStage<Optional<State>> navigate(Scheduler scheduler, State state, Object action) {
        var next = act(state, action);
        // An unsuccessful claim returns to details on acknowledgement. Its old preview is invalid.
        if (next.isPresent() && (action instanceof Browse || action == Ack.ACK && !state.feedback.isEmpty())) {
            return load(scheduler, false, next.get()::withClaims);
        }
        return CompletableFuture.completedFuture(next);
    }

    UiIntent<?> view(State state) {
        if (!state.feedback.isEmpty()) return result(state.feedback, state.resultPage);
        if (state.offer == null) return list(state.index, state.claims);
        KitDefinition kit = kitService.getKit(state.offer.id);
        if (kit == null) return result(List.of(label("kits.kit.not_found", Arg.string("kit", state.offer.id))), state.resultPage);
        if (state.confirming) return purchase(state.offer, kit);
        return detail(state, kit);
    }

    private Layout<Object> result(List<Text> feedback, int requested) {
        Text title = clean(label("kits.gui.title"));
        var body = feedback.stream().map(this::clean).toList();
        var plain = Notice.builder(title).theme(Theme.DARK).body(body).build();
        return KitPanel.page(title, plain, scope -> {
            var rows = new ArrayList<Entry>();
            body.forEach(text -> wrap(scope, rows, text, BODY));
            int pages = Math.max(1, Math.ceilDiv(rows.size(), 9));
            int page = Math.clamp(requested, 0, pages-1);
            var visible = rows.subList(page*9, Math.min(rows.size(), page*9+9));
            int cardHeight = Math.min(93, 45 + Math.max(0, visible.size()-2)*9);
            int height = pages > 1 ? 162 : Math.min(162, 108 + Math.max(0, visible.size()-2)*9);
            var p = new KitPanel<Object>(scope, 288, height);
            p.header(Material.NETHER_STAR, title, Text.plain(""), title);
            p.tile(0, 31, 288, cardHeight, CARD);
            for (int i = 0; i < visible.size(); i++) {
                p.canvas.at(6, 36+i*9, Node.<Object>text(visible.get(i).text).size(BODY).color(WHITE));
            }
            p.pages(130, page, pages, clean(label("kits.gui.previous_page")), clean(label("kits.gui.next_page")), ResultPage::new);
            p.button(0, height-18, 288, clean(label("kits.panel.ok")), Ack.ACK, "ack");
            return p.canvas.build();
        });
    }

    private UiIntent<?> purchase(Offer offer, KitDefinition kit) {
        Text title = clean(label("kits.gui.confirm"));
        Text name = clean(KitMessages.name(messages, kit, false));
        String amount = KitPrice.format(offer.price);
        Text price = clean(label("kits.gui.price_line", Arg.string("price", amount)));
        Text cancel = clean(label("kits.panel.cancel"));
        Text pay = clean(label("kits.panel.pay", Arg.string("price", amount)));
        var plain = Choice.<Object>builder(title).theme(Theme.DARK).addBody(name).addBody(price)
                .option(false, cancel).option(true, pay).cancel(clean(label("kits.panel.leave"))).build();
        // A plain dialog can scroll when a custom kit or currency cannot fit nine small lines.
        if (plain(name).length() + amount.length() > 180) return plain;
        Text panelPrice = plain(name).length() + plain(price).length() > 180 ? Text.plain(amount) : price;
        return KitPanel.page(title, plain, scope -> {
            boolean wide = scope.width(name, TITLE, true) + scope.width(panelPrice, TITLE, true) > 222;
            var p = new KitPanel<Object>(scope, 288, wide ? 162 : 108);
            p.header(Material.NETHER_STAR, title, clean(label("kits.panel.paid")), title);
            p.tile(0, 31, 288, wide ? 99 : 45, CARD);
            p.slot(10, 42, material(kit.getIcon()));
            if (wide) {
                int y = 36;
                for (Text value : List.of(name, panelPrice)) {
                    StringBuilder line = new StringBuilder();
                    for (int cp : scope.plain(value).codePoints().toArray()) {
                        if (scope.width(Text.plain(line.toString() + Character.toString(cp)), SMALL, false) > 238) {
                            p.drawText(41, y, Text.plain(line.toString()), SMALL, WHITE, false);
                            y += 9;
                            line.setLength(0);
                        }
                        line.appendCodePoint(cp);
                    }
                    p.drawText(41, y, Text.plain(line.toString()), SMALL, value == panelPrice ? GOLD : WHITE, false);
                    y += 9;
                }
            } else {
                p.drawText(41, 45, name, TITLE, WHITE, true);
                p.right(272, 45, 231, panelPrice, TITLE, GOLD, true);
            }
            p.drawText(41, wide ? 117 : 63, clean(label("kits.panel.charge")), SMALL, MUTED, false);
            p.button(0, wide ? 144 : 90, 141, cancel, false, "cancel-" + offer.id);
            Text action = scope.width(pay, SMALL, true) <= 135 ? pay : clean(label("kits.panel.pay_short"));
            p.button(147, wide ? 144 : 90, 141, action, true, "pay-" + offer.id);
            return p.canvas.build();
        });
    }

    Optional<State> act(State state, Object action) {
        if (!player.isOnline()) return UiPage.end();
        if (player.isDead() || !world.equals(player.getWorld().getUID())) return refuse(label("kits.gui.interrupted"));
        if (!config.isEnabled()) return refuse(label("kits.disabled"));
        if (!player.hasPermission("ultikits.kits.use")) return refuse(label("kits.claim.no_permission"));
        if (action instanceof ResultPage(int page)) {
            return UiPage.next(new State(state.index, state.offer, state.part, state.confirming, state.feedback, page, state.claims));
        }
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
            return UiPage.next(new State(index, selected, part, false, List.of(), 0, state.claims));
        }
        if (action == Ack.ACK || Boolean.FALSE.equals(action)) {
            return UiPage.next(new State(state.index, offer, state.part, false, List.of(), 0, state.claims));
        }
        if (state.confirming) {
            if (!Boolean.TRUE.equals(action)) return UiPage.end();
        } else {
            if (!(action instanceof Claim claim) || !claim.offer.equals(offer)) return UiPage.end();
            if (offer.price > 0) return UiPage.next(new State(state.index, offer, state.part, true, List.of(), 0, state.claims));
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
            return UiPage.next(new State(state.index, state.offer, state.part, false, List.of(), 0, state.claims));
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

    private Layout<Object> list(int requested, ClaimSnapshot claims) {
        int size = Math.min(8, config.getKitsPerPage());
        var kits = kitService.getAvailableKits(player);
        int pages = Math.max(1, Math.ceilDiv(kits.size(), size));
        int index = Math.clamp(requested, 0, pages - 1);
        Text title = clean(label("kits.gui.title"));
        Text intro = label("kits.gui.choose", Arg.number("count", kits.size()));
        if (kits.isEmpty()) {
            Text empty = clean(label("kits.gui.empty"));
            return KitPanel.page(title, Notice.builder(title).theme(Theme.DARK).addBody(empty).build(), scope -> {
                var p = new KitPanel<Object>(scope, 288, 108);
                p.header(Material.NETHER_STAR, title, clean(label("kits.panel.count", Arg.number("count", 0))), title);
                p.slot(133, 43, Material.BUNDLE);
                p.center(144, 81, 276, empty, BODY, MUTED, false);
                return p.canvas.build();
            });
        }
        var plain = Choice.<Object>builder(title).theme(Theme.DARK).columns(1).addBody(intro);
        if (pages > 1) plain.addBody(counter(index, pages));
        var cards = new ArrayList<KitCard>();
        for (var kit : kits.subList(index * size, Math.min(kits.size(), (index + 1) * size))) {
            var offer = new Offer(kit.getName(), kit.getPrice(), kit.getItems());
            var action = new Details(index, offer, 0);
            var name = KitMessages.name(messages, kit, false);
            var status = status(kit, claims);
            var summary = label("kits.gui.summary", Arg.text("kit", name), Arg.text("price", price(offer)),
                    Arg.text("status", status.text));
            Text plainName = clean(name);
            Text plainSummary = clean(summary);
            plain.option(new ChoiceOption<>(action, dialogName(name), summary));
            Material icon = material(kit.getIcon());
            Text tag = kit.isFree() ? clean(label("kits.panel.free")) : clean(Text.plain(KitPrice.format(offer.price)));
            cards.add(new KitCard(icon, plainName, tag, kit.isFree(), clean(status.text), status.tone,
                    plainSummary, hint(summary), action));
        }
        if (index > 0) plain.option(new Browse(index - 1), clean(label("kits.gui.previous_page")));
        if (index + 1 < pages) plain.option(new Browse(index + 1), clean(label("kits.gui.next_page")));
        return KitPanel.page(title, plain.build(), scope -> {
            var p = new KitPanel<Object>(scope, 288, 162);
            var count = Arg.number("count", kits.size());
            p.header(Material.NETHER_STAR, title, clean(kits.size() == 1
                    ? label("kits.panel.count_one", count) : label("kits.panel.count", count)), title);
            for (int i = 0; i < cards.size(); i++) card(p, cards.get(i), i, cards.size() == 1 ? 288 : 142);
            p.canvas.at(3, 144, p.line(clean(label("kits.panel.select")), 170, BODY, MUTED, false));
            p.pages(144, index, pages, clean(label("kits.gui.previous_page")), clean(label("kits.gui.next_page")), Browse::new);
            return p.canvas.build();
        });
    }

    static Material material(String configured) {
        Material icon = Material.matchMaterial(configured);
        if (icon == null || !icon.isItem() || icon.isAir()) return Material.BUNDLE;
        return switch (icon) {
            case GRASS_BLOCK -> Material.OAK_SAPLING;
            default -> icon;
        };
    }

    private record Entry(Text text, Material icon, Text original, Text effect) {
        Entry(Text text, Material icon, Text original) { this(text, icon, original, null); }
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
        return new Entry(label("kits.gui.stack", Arg.component("item", panel), count),
                material(type.name()), label("kits.gui.stack", Arg.component("item", nativeName.append(Component.text(suffix))), count),
                details.isEmpty() ? null : Text.plain(String.join(", ", details)));
    }

    private static boolean closingPunctuation(int cp) {
        return switch (Character.getType(cp)) {
            case Character.END_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION -> true;
            case Character.OTHER_PUNCTUATION -> Character.UnicodeBlock.of(cp) == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION
                    || Character.UnicodeBlock.of(cp) == Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS;
            default -> false;
        };
    }

    private void wrap(BuildScope scope, List<Entry> rows, Text original, FontSize size) {
        String value = plain(original).strip();
        var breaks = BreakIterator.getLineInstance(scope.locale());
        breaks.setText(value);
        for (int start = 0; start < value.length();) {
            int end = start;
            while (end < value.length()) {
                int next = value.offsetByCodePoints(end, 1);
                if (end > start && scope.width(Text.plain(value.substring(start, next)), size, false) > 276) break;
                end = next;
            }
            if (end < value.length()) {
                int boundary = breaks.preceding(end + 1);
                if (boundary > start) end = boundary;
                while (value.offsetByCodePoints(end, -1) > start && closingPunctuation(value.codePointAt(end)))
                    end = value.offsetByCodePoints(end, -1);
            }
            rows.add(new Entry(Text.plain(size == BODY ? value.substring(start, end) : value.substring(start, end).stripTrailing()), null, original));
            start = end;
        }
    }

    private Layout<Object> detail(State state, KitDefinition kit) {
        var requirements = new ArrayList<Entry>();
        int required = kit.getLevelRequired(), level = player.getLevel();
        boolean locked = kit.hasLevelRequirement() && level < required;
        Text need = label("kits.gui.level_line", Arg.number("level", required));
        if (kit.hasLevelRequirement()) requirements.add(new Entry(need, null));
        if (kit.hasPermission()) requirements.add(new Entry(label("kits.gui.permission", Arg.string("permission", kit.getPermission())), null));
        Text cooldown = kit.isOneTime() ? label("kits.gui.once")
                : label("kits.gui.duration", Arg.number("seconds", kit.getCooldown()));
        var descriptions = KitMessages.description(messages, kit);
        var stacks = new ArrayList<Entry>();
        ItemStack[] items = kitService.readItems(kit);
        if (items != null) for (var item : items) {
            if (item != null && !item.getType().isAir()) stacks.add(stack(item));
        }
        Text title = clean(label("kits.gui.title"));
        Text name = KitMessages.name(messages, kit, false);
        Text cost = price(state.offer);
        var status = status(kit, state.claims);
        Text stateLine = label("kits.gui.status_line", Arg.text("status", status.text));
        var body = new ArrayList<>(requirements);
        body.add(new Entry(cooldown, null));
        descriptions.forEach(t -> body.add(new Entry(t, null)));
        if (stacks.isEmpty()) body.add(new Entry(label("kits.gui.no_items"), null));
        body.addAll(stacks);
        int plainPages = Math.ceilDiv(body.size(), 4);
        int plainPart = Math.clamp(state.part, 0, plainPages-1);
        var plain = Choice.<Object>builder(title).theme(Theme.DARK)
                .addBody(dialogName(name)).addBody(clean(cost)).addBody(clean(stateLine));
        body.subList(plainPart*4, Math.min(body.size(), plainPart*4+4))
                .forEach(e -> plain.addBody(Text.literal(withoutColor(messages.render(e.original, player)))));
        var back = new Browse(state.index);
        var claim = new Claim(state.offer);
        var backText = clean(label("kits.gui.back"));
        var claimText = clean(label("kits.gui.claim"));
        plain.option(back, backText);
        if (plainPages > 1) {
            plain.addBody(counter(plainPart, plainPages));
            if (plainPart > 0) plain.option(new Details(state.index, state.offer, plainPart-1), clean(label("kits.gui.previous_page")));
            if (plainPart+1 < plainPages) plain.option(new Details(state.index, state.offer, plainPart+1), clean(label("kits.gui.next_page")));
        }
        plain.option(claim, claimText);
        return KitPanel.page(title, plain.build(), scope -> {
            var rows = new ArrayList<>(requirements);
            descriptions.forEach(t -> wrap(scope, rows, t, SMALL));
            if (stacks.isEmpty()) rows.add(new Entry(label("kits.gui.no_items"), null));
            int introPages = stacks.isEmpty() ? 0 : Math.ceilDiv(Math.max(0, rows.size()-2), 3);
            int offset = locked && (!stacks.isEmpty() || rows.size() > 2) ? 1 : 0;
            int pages = offset + introPages + (stacks.isEmpty() ? Math.ceilDiv(rows.size(), 3) : Math.ceilDiv(stacks.size(), 3));
            int part = Math.clamp(state.part, 0, pages-1);
            int start = Math.max(0, part-offset) * 3;
            boolean gauge = locked && part == 0;
            int end = Math.min(rows.size(), start + (stacks.isEmpty() || part-offset < introPages ? 3 : 2));
            var notes = rows.subList(Math.min(start, rows.size()), end);
            int first = (part-offset-introPages)*3;
            var visible = first < 0 || stacks.isEmpty() ? List.<Entry>of() : stacks.subList(first, Math.min(first+3, stacks.size()));
            int y = pages > 1 || notes.size() > 1 ? 144 : 126;
            var p = new KitPanel<Object>(scope, 288, y+18);
            Material icon = material(kit.getIcon());
            p.header(icon, clean(name), clean(cost), hint(name));
            if (gauge) {
                var gap = Arg.number("level", required - level);
                p.locked(icon, level, required, clean(stateLine), clean(need),
                        clean(label("kits.panel.current", Arg.number("level", level))),
                        clean(required - level == 1 ? label("kits.panel.missing_one", gap) : label("kits.panel.missing", gap)));
                if (offset == 0) p.drawText(11, 108, clean(label("kits.gui.no_items")), SMALL, MUTED, false);
            } else {
                p.canvas.at(4, 36, Node.hover(clean(stateLine), hint(stateLine),
                        p.line(clean(stateLine), 170, BODY, status.tone == Tone.SUCCESS ? GREEN : GOLD, true)));
                p.right(283, 36, 105, clean(cooldown), SMALL, MUTED, false);
                for (int i = 0; i < notes.size(); i++) {
                    var e = notes.get(i);
                    p.canvas.at(4, 45+i*9, Node.hover(clean(e.text), hint(e.original), p.line(clean(e.text), 280, SMALL, MUTED, false)));
                }
                for (int i = 0; i < visible.size(); i++) {
                    var e = visible.get(i);
                    p.item(i, notes.isEmpty() ? 51 : 46+notes.size()*9, e.icon, clean(e.text), e.effect, hint(e.original));
                }
            }
            p.pages(130, part, pages, clean(label("kits.gui.previous_page")), clean(label("kits.gui.next_page")),
                    n -> new Details(state.index, state.offer, n));
            p.button(0, y, 105, backText, back, "back-" + state.offer.id);
            p.button(110, y, 178, claimText, locked ? null : claim, "claim-" + state.offer.id);
            return p.canvas.build();
        });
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

    private Text dialogName(Text name) {
        // KitMessages returns literals for operator-defined names and translations for stock names.
        return name instanceof Text.Translated ? clean(name) : name;
    }

    private static Component withoutColor(Component line) {
        return line.color(null).children(line.children().stream().map(KitBrowserGui::withoutColor).toList());
    }

    private Text clean(Text text) {
        return Text.plain(plain(text));
    }

    private Text counter(int index, int pages) {
        return label("kits.gui.page", Arg.number("page", index + 1), Arg.number("pages", pages));
    }

    private Text price(Offer offer) {
        return offer.price <= 0 ? label("kits.gui.free_price_line")
                : label("kits.gui.price_line", Arg.string("price", KitPrice.format(offer.price)));
    }

    private record Status(Text text, Tone tone) {}

    private Status status(KitDefinition kit, ClaimSnapshot claims) {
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
        long remaining = claims.remaining(kit, clock.millis());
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
