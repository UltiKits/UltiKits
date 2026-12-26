package com.ultikits.plugins.kits;

import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.ItemEntityMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * A world that records each natural item drop as it is when it enters the world: after the caller's consumer ran, and
 * before the caller gets the item back. A property set on the returned item is therefore not in the record.
 * <p>
 * MockBukkit's own dropped item does not implement {@code setCanMobPickup}; calling it aborts the test, which JUnit
 * reports as skipped instead of failed.
 */
public final class DropRecordingWorld extends WorldMock {
    private final List<Drop> drops = new ArrayList<>();

    /** Adds a recording world to the running mock server. */
    public static DropRecordingWorld create() {
        DropRecordingWorld world = new DropRecordingWorld();
        world.setName("drops");
        MockBukkit.getMock().addWorld(world);
        return world;
    }

    public List<Drop> drops() {
        return List.copyOf(drops);
    }

    @Override
    public Item dropItemNaturally(Location location, ItemStack stack, Consumer<? super Item> beforeSpawn) {
        RecordedItem item = new RecordedItem(MockBukkit.getMock(), stack);
        if (beforeSpawn != null) {
            beforeSpawn.accept(item);
        }
        drops.add(new Drop(stack.clone(), location.clone(), item.getOwner(), item.canMobPickup()));
        return item;
    }

    public record Drop(ItemStack stack, Location location, UUID owner, boolean mobsCanPickUp) { }

    private static final class RecordedItem extends ItemEntityMock {
        private boolean mobsCanPickUp = true;

        private RecordedItem(ServerMock server, ItemStack stack) {
            super(server, UUID.randomUUID(), stack);
        }

        @Override
        public boolean canMobPickup() {
            return mobsCanPickUp;
        }

        @Override
        public void setCanMobPickup(boolean canMobPickup) {
            mobsCanPickUp = canMobPickup;
        }
    }
}
