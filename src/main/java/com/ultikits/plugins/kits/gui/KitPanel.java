package com.ultikits.plugins.kits.gui;

import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.*;
import com.ultikits.ultitools.ui.layout.*;
import org.bukkit.Material;

import static com.ultikits.ultitools.ui.layout.FontSize.*;

/** Coordinates are panel pixels. Text baselines share the nine-pixel grid. */
final class KitPanel<A> {
    static final int INK = 0x151929, CARD = 0x252c41, WHITE = 0xfff9ee, MUTED = 0xc0c9df,
        ACCENT = 0xffd878, GOLD = 0xffdb87, GREEN = 0x91edb4;
    private static final Node<?> LANDSCAPE = landscape();
    final Canvas.Builder<A> canvas;
    final BuildScope scope;

    KitPanel(BuildScope scope, int width, int height) {
        this.scope = scope;
        canvas = Canvas.builder(width, height);
    }

    static <A> Layout<A> page(Text title, UiIntent<? extends A> plain, UiComponent<A> drawing) {
        return Layout.<A>builder(title).theme(Theme.DARK).noTitle()
            .style(LayoutPart.PLATE, (style, state) -> style.fill(INK).border(0x57647d))
            .style(LayoutPart.LEAVE, (style, state) -> style.fill(CARD).textColor(MUTED)
                .border(0x0d1120).borderWidth(1).radius(0).bold(false))
            .fallback(plain).root(drawing).build();
    }

    void rect(int x, int y, int w, int h, int color) {
        canvas.at(x, y, Shape.rectangle().width(w).height(h).fill(color).build());
    }

    void tile(int x, int y, int w, int h, int color) {
        canvas.at(x, y, Shape.rectangle().width(w).height(h).radius(1).fill(color).build());
    }

    void drawText(int x, int y, Text text, FontSize size, int color, boolean bold) {
        canvas.at(x, y, line(text, 288-x, size, color, bold));
    }

    void right(int edge, int y, int limit, Text text, FontSize size, int color, boolean bold) {
        int width = Math.clamp(scope.width(text, size, bold), 1, limit);
        canvas.at(edge-width, y, line(text, width, size, color, bold));
    }

    void chevron(int x, int y, boolean next, int color) {
        int tail = x + (next ? 0 : 2);
        rect(tail, y, 1, 2, color);
        rect(tail, y + 3, 1, 2, color);
        rect(x + 1, y + 1, 1, 3, color);
        rect(x + (next ? 2 : 0), y + 2, 1, 1, color);
    }

    private static Node<?> landscape() {
        var p = new KitPanel<Void>(null, 76, 25);
        p.rect(5, 14, 66, 11, 0x813d6e);
        p.rect(11, 17, 54, 8, 0xb66176);
        p.rect(17, 20, 42, 5, 0xffb769);
        for (int i = 0; i < 7; i++) {
            p.rect(3 + (i * 17 + 7) % 70, 2 + i * 7 % 16, i % 2 + 1, 1, i % 2 == 0 ? 0xb66176 : ACCENT);
        }
        p.tile(36, 3, 8, 8, 0xffedba);
        for (int i = 0; i < 2; i++) {
            int x = 23 + i * 32, h = 12 + i * 2;
            for (int k = h; k > 0; k -= 2) {
                p.rect(x - k, 23 - h + k, 2 * k, 2, 0x813d6e);
            }
        }
        p.rect(44, 17, 13, 7, INK);
        for (int j = 0; j < 4; j++) p.rect(42 + 2*j, 16 - j*2, 17 - 4*j, 2, INK);
        p.rect(46, 19, 2, 3, 0xffdc81);
        p.rect(53, 19, 2, 3, 0xffdc81);
        p.rect(0, 23, 12, 2, INK);
        p.rect(58, 23, 18, 2, INK);
        int[] heights = {13, 18, 11, 8, 10, 16};
        for (int i = 0; i < heights.length; i++) {
            int x = i < 4 ? 5 + i * 5 : 65 + (i - 4) * 5, h = heights[i], step = (h - 3) / 3;
            p.rect(x - 1, 25 - h, 2, h, INK);
            for (int k = 1; k <= 3; k++) p.rect(x - k, 27 - h + (k - 1) * step, 2*k, step, INK);
        }
        return p.canvas.build();
    }

    Node<A> line(Text text, int width, FontSize size, int color, boolean bold) {
        return Node.box(Style.builder().width(width).build(), Node.<A>text(text)
                .size(size).color(color).bold(bold).overflow(Node.Overflow.ELLIPSIS));
    }

    void center(int x, int y, int width, Text text, FontSize size, int color, boolean bold) {
        int w = Math.min(width, scope.width(text, size, bold));
        canvas.at(x - w / 2, y, line(text, Math.max(1, w), size, color, bold));
    }

    @SuppressWarnings("unchecked") // Static artwork has no actions.
    void header(Material icon, Text title, Text info, Text hint) {
        tile(0, 0, 288, 26, 0x493050);
        int w = Math.min(135, scope.width(info, BODY, false));
        int end = 281 - w;
        if (end >= 185 && scope.width(title, TITLE, true) <= 80) canvas.at(108, 0, (Node<A>) LANDSCAPE);
        rect(1, 25, 286, 1, ACCENT);
        rect(1, 24, 38, 1, ACCENT);
        canvas.at(6, 5, Node.icon(UiIcon.item(icon), 16));
        int room = end - 32;
        var size = scope.width(title, TITLE, true) <= room ? TITLE : SMALL;
        var name = line(title, Math.min(room, Math.max(1, scope.width(title, size, true))), size, WHITE, true);
        canvas.at(27, 9, Node.hover(title, hint, name));
        if (w > 0) canvas.at(end, 9, Node.hover(info, info, line(info, w, BODY, ACCENT, false)));
    }

    void slot(int x, int y, Material icon) {
        tile(x, y, 22, 22, 0x0d1120);
        rect(x+2, y+21, 18, 1, 0x4d5970);
        canvas.at(x+3, y+3, Node.icon(UiIcon.item(icon), 16));
    }

    void button(int x, int y, int w, Text text, A action, String key) {
        var b = new KitPanel<A>(scope, w, 18);
        boolean primary = x > 0 && action != null;
        b.tile(0, 0, w, 18, 0x0d1120);
        b.tile(0, 0, w, 16, primary ? ACCENT : action == null ? CARD : 0x38435c);
        b.rect(2, 0, w-4, 1, primary ? 0xfff1ab : 0x57647d);
        b.rect(1, 15, w-2, 1, primary ? 0xb59654 : 0x283041);
        b.center(w/2, 5, w-6, text, scope.width(text, BODY, primary) > w-6 ? SMALL : BODY,
                primary ? INK : action == null ? MUTED : WHITE, primary);
        Node<A> node = b.canvas.build();
        if (action != null) node = Node.target(text, action, node).key(key).hint(text);
        canvas.at(x, y, node);
    }

    void pages(int y, int index, int count, Text previous, Text next, java.util.function.IntFunction<A> action) {
        if (count <= 1) return;
        for (int i = 0; i < 2; i++) {
            int page = index + (i == 0 ? -1 : 1);
            boolean on = page >= 0 && page < count;
            var b = new KitPanel<A>(scope, 27, 16);
            b.tile(0, 0, 27, 16, on ? 0x30394f : CARD);
            b.chevron(12, 6, i == 1, on ? ACCENT : MUTED);
            Node<A> key = b.canvas.build();
            if (on) key = Node.target(i == 0 ? previous : next, action.apply(page), key)
                    .key(i == 0 ? "pager.PREVIOUS" : "pager.NEXT");
            canvas.at(182+i*79, y-4, key);
        }
        center(235, y, 50, Text.plain((index+1) + "/" + count), BODY, WHITE, false);
    }

    record KitCard(Material icon, Text name, Text price, boolean free, Text status, Tone tone,
                Text summary, Text hint, KitBrowserGui.Details action) {}

    static void card(KitPanel<Object> panel, KitCard row, int i, int w) {
        var c = new KitPanel<Object>(panel.scope, w, 24);
        boolean ready = row.tone == Tone.SUCCESS;
        c.tile(0, 0, w, 24, ready ? 0x333044 : CARD);
        c.rect(1, 23, w-2, 1, ready ? 0x8d684a : 0x42506b);
        c.slot(2, 1, row.icon);
        int price = Math.clamp(c.scope.width(row.price, SMALL, false), 1, w-65);
        c.canvas.at(29, 4, c.line(row.name, w-39-price, BODY, WHITE, true));
        c.canvas.at(w-6-price, 4, c.line(row.price, price, SMALL, row.free ? MUTED : GOLD, false));
        c.canvas.at(29, 13, c.line(row.status, w-39, SMALL,
                ready ? GREEN : row.tone == Tone.WARNING ? GOLD : MUTED, false));
        if (ready) c.chevron(w-10, 14, true, GREEN);
        panel.canvas.at(i%2*146, 32+i/2*27, Node.target(row.summary, (Object) row.action, c.canvas.build())
                .key("kit-" + row.action.offer().id()).hint(row.hint));
    }

    void item(int i, int y, Material icon, Text name, Text effect, Text hint) {
        var c = new KitPanel<A>(scope, 94, 61);
        c.tile(0, 0, 94, 61, i == 0 ? 0x392f50 : i == 1 ? 0x25374b : 0x422d3a);
        c.rect(2, 60, 90, 1, i == 0 ? 0xa58cdd : i == 1 ? 0x8ebcde : 0xd37a79);
        c.rect(23, 13, 5, 1, ACCENT);
        c.rect(25, 11, 1, 5, ACCENT);
        c.rect(65, 18, 2, 2, GOLD);
        c.rect(71, 7, 1, 1, WHITE);
        c.canvas.at(39, 6, Node.icon(UiIcon.item(icon), 16));
        c.center(47, 30, 89, name, scope.width(name, BODY, true) <= 89 ? BODY : SMALL, WHITE, true);
        if (effect != null) c.center(47, 48, 84, effect, SMALL, MUTED, false);
        canvas.at(i*97, y, Node.hover(name, hint, c.canvas.build()));
    }

    void locked(Material icon, int level, int required, Text reason, Text need, Text current, Text missing) {
        tile(0, 31, 288, 47, CARD);
        slot(9, 44, icon);
        canvas.at(40, 45, line(reason, 146, MEDIUM, GOLD, true));
        drawText(40, 63, need, BODY, MUTED, false);
        right(276, 45, 86, current, MEDIUM, WHITE, false);
        for (int i = 0; i < 30; i++) rect(11+i*9, 87, 7, 4, i < 30L*level/required ? ACCENT : 0x4d566d);
        canvas.at(11, 99, line(missing, 165, BODY, MUTED, false));
        right(276, 99, 96, Text.plain(level + " / " + required), BODY, ACCENT, false);
    }
}
