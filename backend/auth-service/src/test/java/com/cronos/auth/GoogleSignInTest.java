package com.cronos.auth;

import com.cronos.auth.security.GoogleTokenVerifier;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.security.Key;
import java.security.KeyPair;
import java.util.Date;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:google_test_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GoogleSignInTest {

    private static final KeyPair PAIR = Jwts.SIG.RS256.keyPair().build();
    private static final KeyPair OTHER = Jwts.SIG.RS256.keyPair().build();

    @TestConfiguration
    static class Keys {
        @Bean @Primary
        GoogleTokenVerifier testVerifier() {
            return new GoogleTokenVerifier("shop") {
                @Override protected Map<String, Key> fetchKeys() { return Map.of("k1", PAIR.getPublic()); }
            };
        }
    }

    @Autowired private MockMvc mvc;

    private static String token(KeyPair pair, String project, String subject, String email, boolean verified, String provider, long seconds) {
        return Jwts.builder().header().keyId("k1").and().issuer("https://securetoken.google.com/" + project).audience().add(project).and()
                .subject(subject).claim("email", email).claim("email_verified", verified).claim("name", "Ana Torres")
                .claim("firebase", Map.of("sign_in_provider", provider))
                .expiration(new Date(System.currentTimeMillis() + seconds * 1000)).signWith(pair.getPrivate(), Jwts.SIG.RS256).compact();
    }

    private ResultActions send(String token) throws Exception {
        return mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON).content("{\"idToken\":\"" + token + "\"}"));
    }

    @Test
    void createsTheAccountOnceAndSignsInAgain() throws Exception {
        for (int i = 0; i < 2; i++) {
            send(token(PAIR, "shop", "g1", "ana@example.com", true, "google.com", 600)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.token").isNotEmpty()).andExpect(jsonPath("$.role").value("USER"))
                    .andExpect(jsonPath("$.firstName").value("Ana")).andExpect(jsonPath("$.lastName").value("Torres"));
        }
    }

    @Test
    void rejectsForgedExpiredForeignOrUnverifiedTokens() throws Exception {
        send(token(OTHER, "shop", "g2", "b@example.com", true, "google.com", 600)).andExpect(status().isUnauthorized());
        send(token(PAIR, "shop", "g2", "b@example.com", true, "google.com", -600)).andExpect(status().isUnauthorized());
        send(token(PAIR, "another", "g2", "b@example.com", true, "google.com", 600)).andExpect(status().isUnauthorized());
        send(token(PAIR, "shop", "g2", "b@example.com", false, "google.com", 600)).andExpect(status().isUnauthorized());
        send(token(PAIR, "shop", "g2", "b@example.com", true, "password", 600)).andExpect(status().isUnauthorized());
        send("not-a-token").andExpect(status().isUnauthorized());
    }

    @Test
    void neverTakesOverAPasswordAccount() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"carla@example.com\",\"password\":\"TestPass123!\",\"firstName\":\"C\",\"lastName\":\"R\"}")).andExpect(status().isCreated());
        send(token(PAIR, "shop", "g3", "carla@example.com", true, "google.com", 600)).andExpect(status().isConflict());
    }
}
