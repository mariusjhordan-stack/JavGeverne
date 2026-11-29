package com.cronos.web.i18n;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.AbstractMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The storefront's texts. English is the source text and the key; every other language is a dictionary keyed by it
 * (the same files the React app used). A text with no translation is shown in English rather than not at all.
 */
@Component
public class Translations {
    public record Language(String code, String name) { }

    public static final List<Language> LANGUAGES = List.of(
            new Language("es", "Español"), new Language("en", "English"), new Language("fr", "Français"),
            new Language("de", "Deutsch"), new Language("it", "Italiano"), new Language("pt", "Português"), new Language("zh", "中文"));
    public static final String DEFAULT = "es";

    private final Map<String, Map<String, String>> dictionaries = new HashMap<>();
    private final Map<String, String> asJson = new HashMap<>();

    public Translations(ObjectMapper json) {
        for (Language language : LANGUAGES) {
            if (language.code().equals("en")) {
                dictionaries.put("en", Map.of());
                asJson.put("en", "{}");
                continue;
            }
            try (InputStream in = new ClassPathResource("i18n/" + language.code() + ".json").getInputStream()) {
                Map<String, String> words = json.readValue(in, new TypeReference<Map<String, String>>() { });
                dictionaries.put(language.code(), Map.copyOf(words));
                asJson.put(language.code(), json.writeValueAsString(words).replace("</", "<\\/"));
            } catch (IOException e) {
                throw new UncheckedIOException("Missing dictionary " + language.code(), e);
            }
        }
    }

    public static boolean supported(String code) {
        return code != null && LANGUAGES.stream().anyMatch(l -> l.code().equals(code));
    }

    /** The dictionary of one language as a map that answers every key: {@code ${t['Selected pieces']}} in a template. */
    public Dictionary of(String language) {
        return new Dictionary(dictionaries.getOrDefault(language, Map.of()));
    }

    /** The same dictionary for the page's scripts, safe to place inside a {@code <script>} element. */
    public String json(String language) {
        return asJson.getOrDefault(language, "{}");
    }

    public static final class Dictionary extends AbstractMap<String, String> {
        private final Map<String, String> words;

        private Dictionary(Map<String, String> words) {
            this.words = words;
        }

        @Override
        public String get(Object key) {
            if (key == null) return "";
            String text = String.valueOf(key);
            return words.getOrDefault(text, text);
        }

        @Override
        public boolean containsKey(Object key) {
            return true;
        }

        @Override
        public Set<Entry<String, String>> entrySet() {
            return words.entrySet();
        }
    }
}
