package com.ultikits.plugins.kits.service;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import org.bukkit.Material;
import org.bukkit.configuration.serialization.ConfigurationSerialization;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiKits.class)
public class LegacyKitStorageTest {
    @Autowired
    private UltiKits plugin;
    @Autowired
    private KitService kits;

    @Test
    void readsReleased6xFixtureWithoutRewritingItsBytes() throws IOException, NoSuchAlgorithmException {
        byte[] original;
        try (var input = getClass().getResourceAsStream("/legacy/storageprobe.yml")) {
            assertThat(input).isNotNull();
            original = input.readAllBytes();
        }
        assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(original)))
                .isEqualTo("349006bcda0a45da4f9388075bc7f67d3bdcbaffa0cec61a6f9ea3c32ba9fc28");
        var installed = Path.of(plugin.getResourceFolderPath(), "kits", "storageprobe.yml");
        Files.write(installed, original);
        kits.loadKits();
        var kit = kits.getKit("storageprobe");
        assertThat(kit).isNotNull();
        var items = readWithFixtureAlias(kit.getItems());
        assertThat(items).hasSize(2);
        var sword = (FixtureStack) items[0];
        assertThat(sword.getType()).isEqualTo(Material.DIAMOND_SWORD);
        assertThat(sword.getAmount()).isEqualTo(1);
        assertThat(sword.components).isEqualTo(Map.of(
                "minecraft:enchantments", "{\"minecraft:sharpness\":3}",
                "minecraft:custom_name", "{bold:1b,color:\"aqua\",text:\"Kits 6.x legacy\"}",
                "minecraft:lore", "[{color:\"gray\",text:\"第一行\"},\"second line\"]",
                "minecraft:enchantment_glint_override", "0b",
                "minecraft:custom_data", "{PublicBukkitValues:{\"kitstorageprobe:marker\":\"legacy-pdc-v1\"}}"));
        var apples = (FixtureStack) items[1];
        assertThat(apples.getType()).isEqualTo(Material.GOLDEN_APPLE);
        assertThat(apples.getAmount()).isEqualTo(7);
        assertThat(apples.components).isEqualTo(Map.of("minecraft:max_stack_size", "16"));
        assertThat(Files.readAllBytes(installed)).isEqualTo(original);
    }

    private ItemStack[] readWithFixtureAlias(String encoded) {
        String alias = ItemStack.class.getName();
        var original = ConfigurationSerialization.getClassByAlias(alias);
        ConfigurationSerialization.registerClass(FixtureStack.class, alias);
        try {
            return kits.deserializeItems(encoded);
        } finally {
            ConfigurationSerialization.unregisterClass(alias);
            if (original != null) {
                ConfigurationSerialization.registerClass(original, alias);
            }
        }
    }

    public static final class FixtureStack extends ItemStack {
        private final Map<?, ?> components;

        private FixtureStack(Map<String, Object> wire) {
            super(Objects.requireNonNull(Material.matchMaterial((String) wire.get("id"))), (int) wire.get("count"));
            components = Map.copyOf((Map<?, ?>) wire.get("components"));
        }

        public static FixtureStack deserialize(Map<String, Object> wire) {
            return new FixtureStack(wire);
        }
    }
}
