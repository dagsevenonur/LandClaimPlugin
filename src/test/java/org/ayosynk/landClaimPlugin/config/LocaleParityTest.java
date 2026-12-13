package org.ayosynk.landClaimPlugin.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class LocaleParityTest {

    private static final Pattern TURKISH_SPECIFIC_CHARS = Pattern.compile("[çğşüöÇĞŞÜÖıİ]");

    @Test
    void allMessagesConfigFieldsExistInTurkishLocaleAndEnglishDefaultsAreClean() throws IOException, IllegalAccessException {
        Path trLocale = Path.of("src", "main", "resources", "locales", "messages_tr-TR.yml");
        assertTrue(Files.exists(trLocale), "Bundled Turkish locale file must exist");

        List<String> lines = Files.readAllLines(trLocale, StandardCharsets.UTF_8);
        Set<String> trKeys = new HashSet<>();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
            int colon = trimmed.indexOf(':');
            if (colon > 0) {
                trKeys.add(trimmed.substring(0, colon).trim());
            }
        }

        MessagesConfig defaults = new MessagesConfig();
        for (Field field : MessagesConfig.class.getDeclaredFields()) {
            if (!Modifier.isPublic(field.getModifiers()) || Modifier.isStatic(field.getModifiers())) continue;
            if (field.getType() != String.class) continue;

            String key = field.getName();
            String value = (String) field.get(defaults);
            assertNotNull(value, "Default en-US message must not be null for key: " + key);
            assertFalse(TURKISH_SPECIFIC_CHARS.matcher(value).find(),
                    "Default en-US message '" + key + "' contains stray Turkish characters: " + value);
            assertTrue(trKeys.contains(key),
                    "Bundled locales/messages_tr-TR.yml is missing key: " + key);
        }
    }
}
