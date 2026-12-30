package com.ultikits.plugins.kits;

import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.context.SimpleContainer;
import com.ultikits.ultitools.manager.PluginManager;
import com.ultikits.ultitools.utils.PluginYmlReader;
import org.bukkit.Bukkit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class FrameworkStartupRefusalTest {
    @Test
    void releasedFrameworkRefusesTheDescriptorLevelBeforePublishingScanningOrEnabling() {
        var module = mock(UltiKits.class);
        var descriptor = PluginYmlReader.read(UltiKits.class);
        when(module.getPluginName()).thenReturn(descriptor.getName());
        when(module.getMinUltiToolsVersion()).thenReturn(Integer.parseInt(descriptor.getApiVersion()));
        var records = new ArrayList<LogRecord>();
        var logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { records.add(record); }
            @Override public void flush() { }
            @Override public void close() { }
        });
        var framework = new PluginManager();
        try (var bukkit = mockStatic(Bukkit.class);
             var core = mockStatic(UltiTools.class);
             var containers = mockConstruction(SimpleContainer.class)) {
            bukkit.when(Bukkit::getLogger).thenReturn(logger);
            core.when(UltiTools::getInstance).thenReturn(mock(UltiTools.class));
            core.when(UltiTools::getPluginVersion).thenReturn(774);

            assertThat(framework.register(module)).isFalse();

            assertThat(framework.getPluginList()).isEmpty();
            // The framework may allocate the module's container before the level gate; a refusal never uses it.
            containers.constructed().forEach(container -> verifyNoInteractions(container));
            verify(module, never()).publishMessageCatalogue();
            verify(module, never()).registerSelf();
            bukkit.verify(Bukkit::getPluginManager, never());
            bukkit.verify(Bukkit::getScheduler, never());
            assertThat(records).singleElement().satisfies(record -> {
                assertThat(record.getThrown()).isNull();
                assertThat(record.getMessage()).contains("ULTI-6020", "requires api-version 71500", "level is 774");
            });
        }
    }
}
