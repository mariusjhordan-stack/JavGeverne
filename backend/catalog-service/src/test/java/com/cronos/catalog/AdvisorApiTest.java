package com.cronos.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"app.gemini.api-key=test-key",
        "spring.datasource.url=jdbc:h2:mem:advisor_test_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql(scripts = "/test-data.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class AdvisorApiTest {

    static volatile String answer = "{}";
    static volatile int status = 200;
    static volatile String sentKey;
    static volatile String sentBody;
    static final HttpServer gemini = start();

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", ex -> {
                sentKey = ex.getRequestHeaders().getFirst("x-goog-api-key");
                sentBody = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                byte[] out = new ObjectMapper().writeValueAsBytes(Map.of("candidates", List.of(
                        Map.of("content", Map.of("parts", List.of(Map.of("text", answer)))))));
                ex.getResponseHeaders().add("Content-Type", "application/json");
                ex.sendResponseHeaders(status, out.length);
                ex.getResponseBody().write(out);
                ex.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("app.gemini.base-url", () -> "http://127.0.0.1:" + gemini.getAddress().getPort());
    }

    @AfterAll
    static void stop() { gemini.stop(0); }

    ResultActions ask(String text) throws Exception {
        return ask(text, "USD");
    }

    ResultActions ask(String text, String currency) throws Exception {
        return mvc.perform(post("/api/advisor/chat").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("language", "es", "currency", currency,
                        "messages", List.of(Map.of("role", "user", "text", text))))));
    }

    String gemini(boolean onTopic, double budget, String... ids) throws Exception {
        return geminiIn(onTopic, budget, "USD", ids);
    }

    String geminiIn(boolean onTopic, double budget, String currency, String... ids) throws Exception {
        return json.writeValueAsString(Map.of("reply", "respuesta", "onTopic", onTopic, "budget", budget,
                "budgetCurrency", currency, "productIds", ids));
    }

    @Test
    void recommendsOnlyRealActiveProductsAndSendsTheCatalogue() throws Exception {
        status = 200;
        answer = gemini(true, 0, CatalogApiTest.SUBMARINER, CatalogApiTest.INACTIVE, "invented");
        ask("Busco un reloj").andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value("respuesta"))
                .andExpect(jsonPath("$.products", hasSize(1)))
                .andExpect(jsonPath("$.products[0].id").value(CatalogApiTest.SUBMARINER));
        assertThat(sentKey).isEqualTo("test-key");
        assertThat(sentBody).contains(CatalogApiTest.SUBMARINER).doesNotContain(CatalogApiTest.INACTIVE);
    }

    @Test
    void neverShowsProductsAboveTheBudget() throws Exception {
        status = 200;
        answer = gemini(true, 1, CatalogApiTest.SUBMARINER);
        ask("Tengo 1 dólar").andExpect(status().isOk()).andExpect(jsonPath("$.products", empty()))
                .andExpect(jsonPath("$.reply", startsWith("No tenemos")));
    }

    @Test
    void aBudgetInSolesIsComparedInDollarsAndRepeatedInSoles() throws Exception {
        status = 200;
        answer = geminiIn(true, 3.38, "PEN", CatalogApiTest.SUBMARINER);
        ask("Tengo 3 soles", "PEN").andExpect(jsonPath("$.products", empty()))
                .andExpect(jsonPath("$.reply", containsString("S/ 3 o menos")));
        assertThat(sentBody).contains("shownPrice").contains("S/ ");
    }

    @Test
    void offTopicAnswersAreReplaced() throws Exception {
        status = 200;
        answer = gemini(false, 0, CatalogApiTest.SUBMARINER);
        ask("Háblame de política").andExpect(status().isOk())
                .andExpect(jsonPath("$.reply", startsWith("Solo puedo ayudarte")))
                .andExpect(jsonPath("$.products", empty()));
    }

    @Test
    void withoutAiTheCatalogueAnswersAndStaysOnTopic() throws Exception {
        status = 403;
        answer = "secret detail";
        ask("Háblame de política").andExpect(status().isOk()).andExpect(jsonPath("$.reply", startsWith("Solo puedo")));
        ask("Tengo 10000 pesos").andExpect(jsonPath("$.products", empty()))
                .andExpect(jsonPath("$.reply", containsString("dólares")));
        ask("Tengo 20000 soles").andExpect(jsonPath("$.products", not(empty())))
                .andExpect(jsonPath("$.products[*].price", everyItem(lessThanOrEqualTo(20000 / 3.38))))
                .andExpect(jsonPath("$.reply", containsString("S/ 20,000")));
        ask("Tengo 20000", "PEN").andExpect(jsonPath("$.products[*].price", everyItem(lessThanOrEqualTo(20000 / 3.38))));
        ask("¿Cuánto cuesta el Submariner?", "EUR").andExpect(jsonPath("$.reply", containsString("€")));
        ask("Tengo 6.000 dólares").andExpect(jsonPath("$.products", not(empty())))
                .andExpect(jsonPath("$.products[*].price", everyItem(lessThanOrEqualTo(6000.0))));
        ask("¿De cuántos mm es el Submariner?").andExpect(jsonPath("$.products[0].id").value(CatalogApiTest.SUBMARINER));
        ask("¿Qué diferencia hay entre automático y cuarzo?").andExpect(jsonPath("$.reply", containsString("pila")));
        ask("¿Cómo lo cuido?").andExpect(jsonPath("$.reply", containsString("paño")));
        ask("¿Cómo compro?").andExpect(jsonPath("$.reply", containsString("bolsa")));
        ask("¿Tiene garantía?").andExpect(jsonPath("$.reply", containsString("No tengo información")));
        ask("¿Cuál es el más barato?").andExpect(jsonPath("$.products", not(empty())));
        ask("¿Qué relojes Omega tienen?").andExpect(jsonPath("$.products[*].brandName", everyItem(is("Omega"))));
        ask("¿Cuánto cuesta el Submariner?").andExpect(jsonPath("$.reply", containsString("precio")))
                .andExpect(jsonPath("$.reply", not(containsString("diámetro"))));
        ask("hola").andExpect(status().isOk())
                .andExpect(jsonPath("$.basic").value(true))
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void malformedModelOutputAndBadRequestsAreRejected() throws Exception {
        status = 200;
        answer = "not json";
        ask("hola").andExpect(status().isOk()).andExpect(jsonPath("$.basic").value(true));
        ask(" ").andExpect(status().isBadRequest());
        ask("x".repeat(1501)).andExpect(status().isBadRequest());
    }
}
