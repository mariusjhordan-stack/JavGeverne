package com.cronos.web.view;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

/**
 * Lucide icons (the set the React app used), inlined in the page: {@code th:utext="${@icons.svg('heart', 15, 'text-gold')}"}.
 * The drawings are copied from the lucide-static package by the build (src/main/js/build/gen-icons.mjs).
 */
@Component("icons")
public class Icons {
    private final Map<String, String> drawings;

    public Icons(ObjectMapper json) throws IOException {
        ClassPathResource file = new ClassPathResource("icons.json");
        if (!file.exists()) {
            drawings = Map.of();
            return;
        }
        try (InputStream in = file.getInputStream()) {
            drawings = json.readValue(in, new TypeReference<Map<String, String>>() { });
        }
    }

    public String svg(String name, int size, String className, double strokeWidth) {
        String drawing = drawings.getOrDefault(name, "");
        String stroke = strokeWidth == Math.rint(strokeWidth) ? String.valueOf((int) strokeWidth) : String.valueOf(strokeWidth);
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"" + size + "\" height=\"" + size + "\" viewBox=\"0 0 24 24\" fill=\"none\""
                + " stroke=\"currentColor\" stroke-width=\"" + stroke + "\" stroke-linecap=\"round\" stroke-linejoin=\"round\""
                + " class=\"lucide lucide-" + name + (className == null || className.isBlank() ? "" : " " + className) + "\" aria-hidden=\"true\">"
                + drawing + "</svg>";
    }

    public String svg(String name, int size, String className) {
        return svg(name, size, className, 2);
    }

    public String svg(String name, int size) {
        return svg(name, size, null, 2);
    }
}
