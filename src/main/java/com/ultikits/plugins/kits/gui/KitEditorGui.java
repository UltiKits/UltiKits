package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.plugins.kits.text.KitMessages;
import com.ultikits.ultitools.abstracts.gui.declarative.core.BuildContext;
import com.ultikits.ultitools.abstracts.gui.declarative.core.Widget;
import com.ultikits.ultitools.abstracts.gui.declarative.engine.DeclarativeGui;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.Container;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.ItemDisplay;
import com.ultikits.ultitools.abstracts.gui.declarative.widgets.ItemSlotArea;
import com.ultikits.ultitools.config.OperatorFiles;
import com.ultikits.ultitools.item.ItemSpec;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Ack;
import com.ultikits.ultitools.ui.BindingMode;
import com.ultikits.ultitools.ui.ClickKind;
import com.ultikits.ultitools.ui.ContainerSpec;
import com.ultikits.ultitools.ui.ContainerSnapshot;
import com.ultikits.ultitools.ui.ContainerState;
import com.ultikits.ultitools.ui.Disposition;
import com.ultikits.ultitools.ui.GridSession;
import com.ultikits.ultitools.ui.SlotContainer;
import com.ultikits.ultitools.ui.StoreAnswer;
import com.ultikits.ultitools.ui.UiResult;
import com.ultikits.ultitools.ui.UiService;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class KitEditorGui extends DeclarativeGui {
    /** The most item stacks the editor can show. */
    public static final int ITEM_SLOTS = 45;
    private static final int SAVE_SLOT = 53;
    private static final int INFO_SLOT = 49;
    private static final int CANCEL_SLOT = 45;

    private final Messages messages;
    private final KitService kitService;
    private final KitDefinition kit;
    private final OperatorFiles.Snapshot source;
    private final EditorInventoryGuard guard;
    private final SlotContainer container;
    private final EditorCustody custody;
    private InventoryView editingView;
    private List<ItemStack> lastContents;
    private List<ItemStack> escrow;

    public KitEditorGui(UiService ui, Scheduler scheduler, Messages messages, Player player,
                        KitService kitService, KitDefinition kit, EditorInventoryGuard guard) {
        super(ui, scheduler, player, "kit_editor_" + kit.getName(), title(messages, kit, player), 6);
        this.messages = messages;
        this.kitService = kitService;
        this.kit = kit;
        source = kit.getLoadedFrom();
        this.guard = guard;
        List<ItemStack> baseline = loadBaseline();
        container = ui.container(ContainerSpec.storage(ITEM_SLOTS).baseline(baseline)
                .disposition(Disposition.COMMIT).store(this::acceptEscrow)
                .undelivered((playerId, items) -> { throw new IllegalStateException("Editor escrow must not refund through the framework"); })
                .onChange(change -> trackChanges()).build());
        lastContents = container.contents();
        custody = new EditorCustody(baseline, this::contents);
    }

    private List<ItemStack> loadBaseline() {
        List<ItemStack> baseline = new ArrayList<>(Collections.nCopies(ITEM_SLOTS, ItemStack.empty()));
        ItemStack[] items = kit.hasItems() ? kitService.readItems(kit) : new ItemStack[0];
        if (items == null) {
            // Save would write the empty grid over the stored items. The opener tells the administrator first.
            throw new IllegalStateException("The stored items of kit " + kit.getName() + " cannot be read");
        }
        // Empty entries keep their place while everything fits; past the grid's end they give way to real stacks.
        List<ItemStack> shown = items.length <= ITEM_SLOTS ? Arrays.asList(items) : stacks(items);
        if (shown.size() > ITEM_SLOTS) {
            throw new IllegalStateException("Kit " + kit.getName() + " stores " + shown.size()
                    + " item stacks, more than the " + ITEM_SLOTS + " the editor shows");
        }
        for (int index = 0; index < shown.size(); index++) {
            if (shown.get(index) != null) {
                baseline.set(index, shown.get(index));
            }
        }
        return baseline;
    }

    /** The real stacks among a kit's stored items, in order. */
    public static List<ItemStack> stacks(ItemStack[] items) {
        return Arrays.stream(items).filter(item -> item != null && !item.isEmpty()).toList();
    }

    private static Text title(Messages messages, KitDefinition kit, Player player) {
        var rendered = messages.render(KitMessages.name(messages, kit, false), player);
        String plain = PlainTextComponentSerializer.plainText().serialize(rendered);
        return Text.literal(Component.text(header(plain), TextColor.color(0x243651), TextDecoration.BOLD));
    }

    // Reserve 160 pixels between the chest margins. The book keeps the complete styled name.
    private static String header(String name) {
        String line = name.replaceAll("\\R", " ");
        int width = 0;
        int end = 0;
        for (int i = 0; i < line.length();) {
            int cp = line.codePointAt(i);
            i += Character.charCount(cp);
            // Conservative bold advances for the vanilla Latin and Unicode fonts.
            width += cp >= 32 && cp < 127 && cp != '@' && cp != '~' ? 7 : 10;
            if (width > 160) return line.substring(0, end) + "...";
            if (width <= 151) end = i;
        }
        return line;
    }

    private static boolean isButtonClick(ClickKind kind) {
        return kind == ClickKind.LEFT || kind == ClickKind.RIGHT;
    }

    @Override
    public Widget build(BuildContext context) {
        var root = Container.builder().child(ItemSlotArea.builder(container)
                .count(ITEM_SLOTS).mode(BindingMode.EDITABLE).build());
        var save = ItemSpec.builder(Material.EMERALD).name(label("kits.editor.save"))
                .lore(List.of(label("kits.editor.save_hint"))).build();
        root.child(ItemDisplay.builder(save).slot(SAVE_SLOT).onClick(click -> {
            if (isButtonClick(click.kind())) {
                save(click.session());
            }
        }).build());

        List<Text> lore = new ArrayList<>();
        lore.add(KitMessages.name(messages, kit, true));
        lore.addAll(KitMessages.description(messages, kit));
        var info = ItemSpec.builder(Material.BOOK).name(Text.literal(Component.text(kit.getName(), NamedTextColor.GOLD)))
                .lore(lore).build();
        root.child(ItemDisplay.builder(info).slot(INFO_SLOT).build());

        var cancel = ItemSpec.builder(Material.BARRIER).name(label("kits.editor.cancel")).build();
        root.child(ItemDisplay.builder(cancel).slot(CANCEL_SLOT).onClick(click -> {
            if (isButtonClick(click.kind())) {
                click.session().close();
            }
        }).build());
        var glass = ItemSpec.builder(Material.GRAY_STAINED_GLASS_PANE).name(Text.plain(" ")).build();
        for (int slot = ITEM_SLOTS; slot < ITEM_SLOTS + 9; slot++) {
            if (slot != CANCEL_SLOT && slot != INFO_SLOT && slot != SAVE_SLOT) {
                root.child(ItemDisplay.builder(glass).slot(slot).build());
            }
        }
        return root.build();
    }

    private Text label(String key) {
        return Text.of(messages.key(key));
    }

    private void trackChanges() {
        lastContents = container.contents();
        if (editingView == null) {
            editingView = viewer().getOpenInventory();
            guard.track(editingView, custody);
        }
    }

    private CompletableFuture<StoreAnswer> acceptEscrow(ContainerSnapshot snapshot) {
        escrow = snapshot.contents();
        return CompletableFuture.completedFuture(StoreAnswer.written());
    }

    private List<ItemStack> contents() {
        if (escrow != null) {
            return escrow;
        }
        return container.state() == ContainerState.ENDED ? lastContents : container.contents();
    }

    private void save(GridSession session) {
        ItemStack[] items = contents().stream().filter(item -> !item.isEmpty()).toArray(ItemStack[]::new);
        KitService.SaveResult result = kitService.saveKitItems(kit.getName(), items, source);
        Arg name = Arg.string("kit", kit.getName());
        switch (result) {
            case SUCCESS -> {
                custody.saved();
                messages.send(viewer(), messages.key("kits.editor.saved"), name);
            }
            case SYSTEM_DISABLED -> messages.send(viewer(), messages.key("kits.disabled"));
            case FILE_CONFLICT -> messages.send(viewer(), messages.key("kits.conflict.not_changed"), name,
                    Arg.string("files", String.join(", ", kitService.conflictingFiles(kit.getName()))));
            case FILE_CHANGED_ON_DISK -> messages.send(viewer(), messages.key("kits.editor.save_file_changed"), name);
            case REFUSED -> messages.send(viewer(), messages.key("kits.editor.save_refused"), name);
            case FAILED -> messages.send(viewer(), messages.key("kits.editor.save_error"));
        }
        session.close();
    }

    @Override
    protected void onGuiClose(UiResult<Ack> result) {
        guard.forget(viewer().getUniqueId(), custody);
        if (editingView != null) {
            custody.cancel(editingView);
            editingView = null;
        }
        escrow = null;
    }
}
