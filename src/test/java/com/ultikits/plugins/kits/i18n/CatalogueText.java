package com.ultikits.plugins.kits.i18n;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.ultitools.text.LocaleResolver;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.internal.TextEngine;
import net.kyori.adventure.audience.Audience;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

public final class CatalogueText implements AutoCloseable, LocaleResolver {
    private final TextEngine engine = new TextEngine(this, Logger.getLogger("UltiKits-tests"));
    private Locale locale = Locale.SIMPLIFIED_CHINESE;

    public CatalogueText(Path overrides) {
        var codeSource = UltiKits.class.getProtectionDomain().getCodeSource().getLocation();
        engine.publish(engine.prepare("ultitools-kits", "UltiTools-Kits", codeSource, overrides, "zh"), this);
    }

    public void language(String code) {
        locale = Locale.forLanguageTag(code);
    }

    public Messages messages() {
        return engine.messagesFor("ultitools-kits");
    }

    @Override
    public Locale resolve(Audience audience) {
        return locale;
    }

    @Override
    public Locale fallback() {
        return locale;
    }

    @Override
    public Optional<Locale> forced() {
        return Optional.of(locale);
    }

    @Override
    public void close() {
        engine.close();
    }

    public static Map<String, String> entries(String code) {
        var location = "/i18n/legacy-" + code + ".json";
        var source = CatalogueText.class.getResourceAsStream(location);
        if (source == null) {
            throw new IllegalArgumentException("Missing legacy fixture " + location);
        }
        try (var reader = new InputStreamReader(source, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, new TypeToken<Map<String, String>>() { }.getType());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String text(String code, String key) {
        var value = entries(code).get(key);
        if (value == null) {
            throw new IllegalArgumentException("Legacy fixture " + code + " has no " + key);
        }
        return value;
    }
}
