package com.ultikits.plugins.kits.gui;

import com.ultikits.plugins.kits.service.OwnedDrops;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

final class EditorCustody {
    private final List<ItemStack> baseline;
    private final Supplier<List<ItemStack>> contents;
    private boolean settled;

    EditorCustody(List<ItemStack> baseline, Supplier<List<ItemStack>> contents) {
        this.baseline = copies(baseline);
        this.contents = contents;
    }

    boolean canRelease(InventoryView view, ItemStack item, int quantity) {
        if (settled || empty(item)) {
            return true;
        }
        long loan = count(baseline, item) - count(contents.get(), item);
        if (loan <= 0) {
            return true;
        }
        Player player = (Player) view.getPlayer();
        long retained = count(Arrays.asList(player.getInventory().getContents()), item);
        if (similar(view.getCursor(), item)) {
            retained += view.getCursor().getAmount();
        }
        return retained - quantity >= loan;
    }

    void saved() {
        settled = true;
    }

    void cancel(InventoryView view) {
        cancel(view, null);
    }

    void cancel(InventoryView view, List<ItemStack> deathDrops) {
        if (settled) {
            return;
        }
        settled = true;
        List<ItemStack> loans = copies(baseline);
        List<ItemStack> contributions = new ArrayList<>();
        for (ItemStack current : contents.get()) {
            if (!empty(current)) {
                int returned = subtract(loans, current, current.getAmount());
                if (returned > 0) {
                    contributions.add(withAmount(current, returned));
                }
            }
        }
        ItemStack cursor = view.getCursor();
        if (!empty(cursor)) {
            int remainder = subtract(loans, cursor, cursor.getAmount());
            if (remainder < cursor.getAmount()) {
                view.setCursor(withAmount(cursor, remainder));
            }
        }
        Player player = (Player) view.getPlayer();
        for (ItemStack loan : loans) {
            if (loan.getAmount() > 0) {
                if (deathDrops == null) {
                    reclaim(player.getInventory(), loan);
                } else {
                    reclaim(deathDrops, loan);
                }
            }
        }
        if (deathDrops != null) {
            deathDrops.addAll(contributions);
        } else {
            contributions.forEach(item -> player.getInventory().addItem(item).values()
                    .forEach(leftover -> OwnedDrops.drop(player, leftover)));
        }
    }

    private static void reclaim(PlayerInventory inventory, ItemStack loan) {
        int remaining = loan.getAmount();
        for (int slot = 0; slot < inventory.getSize() && remaining > 0; slot++) {
            ItemStack held = inventory.getItem(slot);
            if (similar(held, loan)) {
                int taken = Math.min(remaining, held.getAmount());
                inventory.setItem(slot, taken == held.getAmount() ? null : withAmount(held, held.getAmount() - taken));
                remaining -= taken;
            }
        }
    }

    private static void reclaim(List<ItemStack> drops, ItemStack loan) {
        int remaining = loan.getAmount();
        var iterator = drops.listIterator();
        while (iterator.hasNext() && remaining > 0) {
            ItemStack held = iterator.next();
            if (similar(held, loan)) {
                int taken = Math.min(remaining, held.getAmount());
                if (taken == held.getAmount()) {
                    iterator.remove();
                } else {
                    iterator.set(withAmount(held, held.getAmount() - taken));
                }
                remaining -= taken;
            }
        }
    }

    private static int subtract(List<ItemStack> loans, ItemStack stack, int amount) {
        int remaining = amount;
        for (ItemStack loan : loans) {
            if (remaining == 0) {
                break;
            }
            if (similar(loan, stack)) {
                int matched = Math.min(remaining, loan.getAmount());
                loan.setAmount(loan.getAmount() - matched);
                remaining -= matched;
            }
        }
        return remaining;
    }

    private static List<ItemStack> copies(List<ItemStack> items) {
        return items.stream().filter(item -> !empty(item)).map(ItemStack::clone).toList();
    }

    private static long count(List<ItemStack> items, ItemStack matching) {
        return items.stream().filter(item -> similar(item, matching)).mapToLong(ItemStack::getAmount).sum();
    }

    private static boolean empty(ItemStack item) {
        return item == null || item.isEmpty();
    }

    private static boolean similar(ItemStack item, ItemStack matching) {
        return !empty(item) && item.isSimilar(matching);
    }

    private static ItemStack withAmount(ItemStack item, int amount) {
        if (amount == 0) {
            return ItemStack.empty();
        }
        ItemStack copy = item.clone();
        copy.setAmount(amount);
        return copy;
    }
}
