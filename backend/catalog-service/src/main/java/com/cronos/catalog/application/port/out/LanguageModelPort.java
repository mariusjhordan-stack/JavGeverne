package com.cronos.catalog.application.port.out;

import com.cronos.catalog.application.dto.ChatMessage;

import java.util.List;
import java.util.Map;

/** A generative language model that answers with JSON following a schema (today: Google Gemini). */
public interface LanguageModelPort {

    /** Code of the CatalogException thrown when no model can answer; the advisor then uses its basic mode. */
    String UNAVAILABLE = "ADVISOR_UNAVAILABLE";

    /** Returns the JSON text of the answer. */
    String generateJson(String instructions, List<ChatMessage> conversation, Map<String, Object> schema);
}
