package com.ultikits.plugins.kits.text;

import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.model.KitPrice;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import org.bukkit.entity.Player;

import java.util.List;

public final class KitMessages {
    private static final List<String> STARTER_EN = List.of("&7A kit for new players", "&7Basic gear and tools");
    private static final List<String> STARTER_ZH = List.of("&7新手专属礼包", "&7包含基础装备和工具");

    private KitMessages() {
    }

    public static Text name(Messages messages, KitDefinition kit, boolean item) {
        String value = kit.getDisplayName();
        if (kit.getName().equals("starter") && (kit.isDisplayNameFromCatalogue()
                || "&aStarter Kit".equals(value) || "&a新手礼包".equals(value))) {
            return Text.of(messages.key("kits.starter.title"));
        }
        if (kit.isDisplayNameFromCatalogue()) {
            return Text.of(messages.key("kits.kit.default_display_name"));
        }
        return Text.literal(item ? LegacyConfigText.itemText(value) : LegacyConfigText.text(value));
    }

    public static List<Text> description(Messages messages, KitDefinition kit) {
        List<String> lines = kit.getDescription();
        if (kit.getName().equals("starter") && (kit.isDescriptionMissing() || lines.equals(STARTER_EN) || lines.equals(STARTER_ZH))) {
            return List.of(Text.of(messages.key("kits.starter.intro")), Text.of(messages.key("kits.starter.gear")));
        }
        return lines.stream().map(LegacyConfigText::itemText).map(Text::literal).toList();
    }

    public static void claim(Messages messages, KitService service, Player player, String name, KitDefinition browserKit,
                             KitService.ClaimResult result) {
        messages.send(player, claimText(messages, service, player, name, browserKit, result));
    }

    public static Text claimText(Messages messages, KitService service, Player player, String name,
                                 KitDefinition browserKit, KitService.ClaimResult result) {
        return switch (result) {
            case SUCCESS -> Text.of(messages.key("kits.claim.success"), browserKit == null
                    ? Arg.string("kit", name) : Arg.text("kit", name(messages, browserKit, false)));
            case NOT_FOUND -> Text.of(messages.key("kits.kit.not_found"), Arg.string("kit", name));
            case NO_PERMISSION -> Text.of(messages.key("kits.claim.no_permission"));
            case INSUFFICIENT_LEVEL -> {
                KitDefinition kit = service.getKit(name);
                yield Text.of(messages.key("kits.claim.level_too_low"), Arg.number("level", kit == null ? 0 : kit.getLevelRequired()));
            }
            case INSUFFICIENT_FUNDS -> {
                if (browserKit != null) {
                    yield Text.of(messages.key("kits.claim.insufficient_funds"));
                } else {
                    KitDefinition kit = service.getKit(name);
                    String price = kit == null ? "?" : KitPrice.format(kit.getPrice());
                    yield Text.of(messages.key("kits.claim.insufficient_funds_price"), Arg.string("price", price));
                }
            }
            case ECONOMY_UNAVAILABLE -> Text.of(messages.key("kits.claim.economy_unavailable"));
            case PAYMENT_FAILED -> Text.of(messages.key("kits.claim.payment_failed"));
            case ALREADY_CLAIMED -> Text.of(messages.key("kits.claim.already_claimed"));
            case ON_COOLDOWN -> {
                KitDefinition kit = service.getKit(name);
                long remaining = kit == null ? 0 : service.getRemainingCooldown(player, kit);
                // The cooldown can expire after the refusal. Keep the reply a duration.
                var duration = remaining > 0 ? service.formatCooldown(remaining, player)
                        : messages.render(messages.key("kits.cooldown.seconds"), player, Arg.number("count", 0));
                yield Text.of(messages.key("kits.claim.on_cooldown"), Arg.component("remaining", duration));
            }
            case INVENTORY_FULL -> Text.of(messages.key("kits.claim.inventory_full"));
            case EMPTY_KIT -> Text.of(messages.key("kits.claim.empty_kit"));
            case NOT_RECORDED -> Text.of(messages.key("kits.claim.not_recorded"));
            case NOT_RECORDED_REFUND_FAILED -> Text.of(messages.key("kits.claim.not_recorded_refund_failed"));
            case SYSTEM_DISABLED -> Text.of(messages.key("kits.disabled"));
        };
    }
}
