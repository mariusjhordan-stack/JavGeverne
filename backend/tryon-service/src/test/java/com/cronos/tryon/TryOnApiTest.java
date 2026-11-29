package com.cronos.tryon;

import com.cronos.tryon.application.port.out.CatalogPort;
import com.cronos.tryon.application.port.out.CatalogProduct;
import com.cronos.tryon.domain.exception.TryOnException;
import com.cronos.tryon.domain.model.ImageFormat;
import com.cronos.tryon.infrastructure.adapter.out.persistence.jpa.PhotoImageJpaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql(scripts = "/test-data.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class TryOnApiTest {

    static final String TOKEN = "test-internal-token-0123456789abcdef0123";
    static final String FIRST = "0f000000-0000-4000-8000-000000000000";
    static final String SUBMARINER = "a1b2c3d4-0001-4000-8000-000000000001";
    static final String DAYTONA = "a1b2c3d4-0002-4000-8000-000000000002";
    static final String SEAMASTER = "a1b2c3d4-0004-4000-8000-000000000004";
    static final String CARRERA = "a1b2c3d4-0005-4000-8000-000000000005";
    static final UUID UNKNOWN_PRODUCT = UUID.fromString("a1b2c3d4-0999-4000-8000-000000000999");
    static final UUID CATALOG_DOWN = UUID.fromString("a1b2c3d4-0998-4000-8000-000000000998");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PhotoImageJpaRepository images;
    @MockBean CatalogPort catalog;

    @BeforeEach
    void catalogue() {
        when(catalog.findProduct(any())).thenAnswer(call -> Optional.of(new CatalogProduct(call.getArgument(0), "Submariner Date", "Rolex")));
        when(catalog.findProduct(UNKNOWN_PRODUCT)).thenReturn(Optional.empty());
        when(catalog.findProduct(CATALOG_DOWN)).thenThrow(
                TryOnException.unavailable(TryOnException.CATALOG_UNAVAILABLE, "Catalog is temporarily unavailable"));
    }

    MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder b, UUID user, String role) {
        return b.header("X-Internal-Token", TOKEN).header("X-User-Id", user.toString())
                .header("X-User-Email", user + "@cronos.test").header("X-User-Role", role);
    }

    MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder b) {
        return as(b, UUID.randomUUID(), "ADMIN").contentType(MediaType.APPLICATION_JSON);
    }

    MockHttpServletRequestBuilder upload(UUID user, String productId, byte[] image, String declaredType) {
        return as(multipart("/api/tryon/photos").file(new MockMultipartFile("image", "photo", declaredType, image))
                .param("productId", productId), user, "USER");
    }

    String uploaded(UUID user, String productId, byte[] image) throws Exception {
        String body = mvc.perform(upload(user, productId, image, "image/jpeg")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asText();
    }

    byte[] storedImage(UUID user, String photoId) throws Exception {
        return mvc.perform(as(get("/api/tryon/photos/" + photoId + "/image"), user, "USER")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
    }

    // ---------- designs ----------

    @Test
    void anyoneCanReadTheDesigns() throws Exception {
        String body = mvc.perform(get("/api/tryon/designs"))
                .andExpect(status().isOk())
                .andExpect(header().stringValues("Cache-Control", "public, max-age=300"))
                .andExpect(jsonPath("$[0].productId").value(FIRST))
                .andExpect(jsonPath("$[0].traits.width").value(0.74))
                .andExpect(jsonPath("$[1].productId").value(SUBMARINER))
                .andExpect(jsonPath("$[1].traits.glb").value("/models/submariner.glb"))
                .andReturn().getResponse().getContentAsString();
        List<String> ids = json.readTree(body).findValuesAsText("productId");
        assertThat(ids).hasSizeGreaterThanOrEqualTo(3).isSortedAccordingTo(Comparator.naturalOrder());

        mvc.perform(get("/api/tryon/designs/" + DAYTONA)).andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(DAYTONA))
                .andExpect(jsonPath("$.traits.subdials", contains(3, 6, 9)))
                .andExpect(jsonPath("$.traits.pushers").value(true))
                .andExpect(jsonPath("$.traits.subRing").value("#0b0c0f"));
        mvc.perform(head("/api/tryon/designs/" + SUBMARINER)).andExpect(status().isOk());
        mvc.perform(get("/api/tryon/designs/" + UUID.randomUUID())).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Design not found")).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(get("/api/tryon/designs/not-a-uuid")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        verifyNoInteractions(catalog);
    }

    @Test
    void administratorSavesReplacesAndRemovesADesign() throws Exception {
        mvc.perform(admin(put("/api/admin/tryon/designs/" + SEAMASTER))
                        .content("{\"traits\":{\"bezel\":\"dive\",\"markers\":\"dots\",\"date\":6,\"guards\":true,\"subdials\":[9],\"width\":1,\"accent\":\"#c8312f\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(SEAMASTER))
                .andExpect(jsonPath("$.traits.bezel").value("dive"))
                .andExpect(jsonPath("$.traits.subdials", contains(9)));
        mvc.perform(get("/api/tryon/designs/" + SEAMASTER)).andExpect(jsonPath("$.traits.date").value(6))
                .andExpect(jsonPath("$.traits.guards").value(true));

        // A second save replaces the whole design, it does not merge.
        mvc.perform(admin(put("/api/admin/tryon/designs/" + SEAMASTER)).content("{\"traits\":{\"glb\":\"/models/seamaster.glb\"}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.traits.glb").value("/models/seamaster.glb"));
        mvc.perform(get("/api/tryon/designs/" + SEAMASTER)).andExpect(jsonPath("$.traits.glb").value("/models/seamaster.glb"))
                .andExpect(jsonPath("$.traits.bezel").doesNotExist());
        mvc.perform(get("/api/tryon/designs")).andExpect(jsonPath("$[*].productId", hasItem(SEAMASTER)));

        mvc.perform(admin(delete("/api/admin/tryon/designs/" + SEAMASTER))).andExpect(status().isNoContent());
        mvc.perform(get("/api/tryon/designs/" + SEAMASTER)).andExpect(status().isNotFound());
        mvc.perform(admin(delete("/api/admin/tryon/designs/" + SEAMASTER))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        // An empty design is allowed: the watch is then drawn from the catalogue facts alone.
        mvc.perform(admin(put("/api/admin/tryon/designs/" + CARRERA)).content("{\"traits\":{}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.traits").isEmpty());
    }

    @Test
    void onlyAdministratorsChangeDesigns() throws Exception {
        String body = "{\"traits\":{\"bezel\":\"dive\"}}";
        mvc.perform(as(put("/api/admin/tryon/designs/" + SUBMARINER), UUID.randomUUID(), "USER")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(as(delete("/api/admin/tryon/designs/" + SUBMARINER), UUID.randomUUID(), "USER")).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/tryon/designs/" + SUBMARINER).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        // Identity headers count only together with the internal token.
        mvc.perform(delete("/api/admin/tryon/designs/" + SUBMARINER).header("X-User-Role", "ADMIN")
                .header("X-User-Id", UUID.randomUUID().toString())).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/admin/tryon/designs/" + SUBMARINER).header("X-Internal-Token", "wrong-token-wrong-token-wrong-token-xx")
                .header("X-User-Role", "ADMIN").header("X-User-Id", UUID.randomUUID().toString())).andExpect(status().isUnauthorized());
        // The public path is read-only, whoever asks.
        mvc.perform(as(put("/api/tryon/designs/" + SUBMARINER), UUID.randomUUID(), "ADMIN")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isMethodNotAllowed());

        mvc.perform(get("/api/tryon/designs/" + SUBMARINER)).andExpect(jsonPath("$.traits.glb").value("/models/submariner.glb"))
                .andExpect(jsonPath("$.traits.bezel").doesNotExist());
        verifyNoInteractions(catalog);
    }

    @Test
    void invalidTraitsAreRejectedNamingTheKey() throws Exception {
        Map<String, String> cases = Map.of(
                "{\"traits\":{\"sparkles\":true}}", "sparkles",
                "{\"traits\":{\"bezel\":\"diamond\"}}", "bezel",
                "{\"traits\":{\"accent\":\"red\"}}", "accent",
                "{\"traits\":{\"guards\":\"yes\"}}", "guards",
                "{\"traits\":{\"date\":13}}", "date",
                "{\"traits\":{\"subdials\":[3,3]}}", "subdials",
                "{\"traits\":{\"glb\":\"/models/../etc.glb\"}}", "glb",
                "{\"traits\":{\"strap\":null}}", "strap");
        for (Map.Entry<String, String> c : cases.entrySet()) {
            mvc.perform(admin(put("/api/admin/tryon/designs/" + SEAMASTER)).content(c.getKey()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_TRAITS"))
                    .andExpect(jsonPath("$.error", containsString("'" + c.getValue() + "'")));
        }
        mvc.perform(admin(put("/api/admin/tryon/designs/" + SEAMASTER)).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_TRAITS"));
        mvc.perform(admin(put("/api/admin/tryon/designs/" + SEAMASTER)).content("{\"traits\":[1,2]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mvc.perform(admin(put("/api/admin/tryon/designs/" + SEAMASTER)).content("not json")).andExpect(status().isBadRequest());
        mvc.perform(admin(put("/api/admin/tryon/designs/not-a-uuid")).content("{\"traits\":{}}")).andExpect(status().isBadRequest());
        mvc.perform(admin(put("/api/admin/tryon/designs/" + SEAMASTER)).contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(get("/api/tryon/designs/" + SEAMASTER)).andExpect(status().isNotFound());
        verifyNoInteractions(catalog); // rejected before the catalogue is asked
    }

    @Test
    void designsAreOnlyForProductsTheCatalogueKnows() throws Exception {
        mvc.perform(admin(put("/api/admin/tryon/designs/" + UNKNOWN_PRODUCT)).content("{\"traits\":{\"bezel\":\"dive\"}}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("Product not found"));
        mvc.perform(admin(put("/api/admin/tryon/designs/" + CATALOG_DOWN)).content("{\"traits\":{\"bezel\":\"dive\"}}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("CATALOG_UNAVAILABLE"));
        mvc.perform(get("/api/tryon/designs/" + UNKNOWN_PRODUCT)).andExpect(status().isNotFound());
        mvc.perform(get("/api/tryon/designs/" + CATALOG_DOWN)).andExpect(status().isNotFound());
    }

    // ---------- photos ----------

    @Test
    void jpegIsKeptAsAFreshJpegWithoutItsMetadata() throws Exception {
        UUID alice = UUID.randomUUID();
        byte[] upload = withExif(jpeg(800, 600, new Color(20, 60, 160)), "GPSLatitude=46.2044N;GPSLongitude=6.1432E");
        assertThat(new String(upload, StandardCharsets.ISO_8859_1)).contains("46.2044N");

        String created = mvc.perform(upload(alice, SUBMARINER, upload, "image/jpeg"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.productId").value(SUBMARINER))
                .andExpect(jsonPath("$.productName").value("Submariner Date"))
                .andExpect(jsonPath("$.brandName").value("Rolex"))
                .andExpect(jsonPath("$.width").value(800))
                .andExpect(jsonPath("$.height").value(600))
                .andReturn().getResponse().getContentAsString();
        JsonNode photo = json.readTree(created);
        String id = photo.get("id").asText();
        assertThat(Instant.parse(photo.get("createdAt").asText())).isBeforeOrEqualTo(Instant.now());

        byte[] stored = mvc.perform(as(get("/api/tryon/photos/" + id + "/image"), alice, "USER"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().stringValues("Cache-Control", "private, max-age=86400"))
                .andExpect(header().stringValues("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", "inline; filename=\"cronos-tryon-" + id + ".jpg\""))
                .andExpect(header().doesNotExist("Pragma"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(stored).hasSize(photo.get("size").asInt()).isNotEqualTo(upload);
        assertThat(ImageFormat.detect(stored)).contains(ImageFormat.JPEG);
        assertThat(segments(stored)).doesNotContain(0xE1); // no APP1: no EXIF, no XMP
        String text = new String(stored, StandardCharsets.ISO_8859_1);
        assertThat(text).doesNotContain("Exif").doesNotContain("46.2044N");
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(stored));
        assertThat(decoded.getWidth()).isEqualTo(800);
        assertThat(decoded.getHeight()).isEqualTo(600);
    }

    @Test
    void transparentPngBecomesAJpegOnWhite_andLargePicturesAreScaledDown() throws Exception {
        UUID bob = UUID.randomUUID();
        BufferedImage source = new BufferedImage(3000, 1000, BufferedImage.TYPE_INT_ARGB); // fully transparent
        Graphics2D g = source.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 1500, 1000); // left half opaque red
        g.dispose();

        String created = mvc.perform(upload(bob, DAYTONA, write(source, "png"), "application/octet-stream"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.width").value(2048))
                .andExpect(jsonPath("$.height").value(683))
                .andReturn().getResponse().getContentAsString();
        byte[] stored = storedImage(bob, json.readTree(created).get("id").asText());

        assertThat(ImageFormat.detect(stored)).contains(ImageFormat.JPEG);
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(stored));
        assertThat(decoded.getWidth()).isEqualTo(2048);
        assertThat(decoded.getHeight()).isEqualTo(683);
        assertThat(decoded.getColorModel().hasAlpha()).isFalse();
        Color red = new Color(decoded.getRGB(300, 340));
        Color white = new Color(decoded.getRGB(1800, 340));
        assertThat(red.getRed()).isGreaterThan(220);
        assertThat(red.getGreen()).isLessThan(40);
        assertThat(red.getBlue()).isLessThan(40);
        assertThat(List.of(white.getRed(), white.getGreen(), white.getBlue())).allMatch(c -> c > 245);
    }

    @Test
    void onlyRealJpegAndPngPicturesOfSensibleSizeAreKept() throws Exception {
        UUID carol = UUID.randomUUID();
        byte[] fakeJpeg = concat(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, "garbage".repeat(50).getBytes(StandardCharsets.US_ASCII));
        byte[] truncatedPng = Arrays.copyOf(png(200, 200), 60);
        expectInvalidImage(carol, "just some text".getBytes(StandardCharsets.UTF_8), "image/png", "Only JPEG and PNG");
        expectInvalidImage(carol, write(new BufferedImage(100, 100, BufferedImage.TYPE_BYTE_INDEXED), "gif"), "image/gif", "Only JPEG and PNG");
        expectInvalidImage(carol, new byte[0], "image/jpeg", "Only JPEG and PNG");
        expectInvalidImage(carol, fakeJpeg, "image/jpeg", "could not be read");
        expectInvalidImage(carol, truncatedPng, "image/png", "could not be read");
        expectInvalidImage(carol, png(63, 200), "image/png", "at least 64 px");
        expectInvalidImage(carol, png(4097, 64), "image/png", "at most 4096 px");
        mvc.perform(as(get("/api/tryon/photos"), carol, "USER")).andExpect(jsonPath("$", hasSize(0)));

        // The declared type is ignored both ways: a real PNG labelled text/plain is accepted.
        mvc.perform(upload(carol, SUBMARINER, png(64, 64), "text/plain")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.width").value(64)).andExpect(jsonPath("$.height").value(64));
    }

    void expectInvalidImage(UUID user, byte[] image, String declaredType, String message) throws Exception {
        mvc.perform(upload(user, SUBMARINER, image, declaredType))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IMAGE"))
                .andExpect(jsonPath("$.error", containsString(message)));
    }

    @Test
    void uploadsNeedBothPartsAndAKnownProduct() throws Exception {
        UUID dave = UUID.randomUUID();
        mvc.perform(as(multipart("/api/tryon/photos").param("productId", SUBMARINER), dave, "USER"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mvc.perform(as(multipart("/api/tryon/photos").file(new MockMultipartFile("image", "p.jpg", "image/jpeg", jpeg(64, 64, Color.GRAY))), dave, "USER"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mvc.perform(upload(dave, "not-a-uuid", jpeg(64, 64, Color.GRAY), "image/jpeg")).andExpect(status().isBadRequest());
        mvc.perform(as(post("/api/tryon/photos"), dave, "USER").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(upload(dave, UNKNOWN_PRODUCT.toString(), jpeg(64, 64, Color.GRAY), "image/jpeg"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("Product not found"));
        mvc.perform(upload(dave, CATALOG_DOWN.toString(), jpeg(64, 64, Color.GRAY), "image/jpeg"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("CATALOG_UNAVAILABLE"));
        mvc.perform(as(get("/api/tryon/photos"), dave, "USER")).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void aCustomerKeepsAtMost24Photos() throws Exception {
        UUID erin = UUID.randomUUID();
        byte[] small = jpeg(64, 64, Color.GRAY);
        String first = uploaded(erin, SUBMARINER, small);
        for (int i = 1; i < 24; i++) {
            uploaded(erin, SUBMARINER, small);
        }
        mvc.perform(upload(erin, SUBMARINER, small, "image/jpeg"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TOO_MANY_PHOTOS"));
        mvc.perform(as(get("/api/tryon/photos"), erin, "USER")).andExpect(jsonPath("$", hasSize(24)));

        // Deleting one makes room again; other customers have their own allowance.
        mvc.perform(as(delete("/api/tryon/photos/" + first), erin, "USER")).andExpect(status().isNoContent());
        uploaded(erin, SUBMARINER, small);
        uploaded(UUID.randomUUID(), SUBMARINER, small);
    }

    @Test
    void photosArePrivateToTheirOwner() throws Exception {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID admin = UUID.randomUUID();
        String older = uploaded(alice, SUBMARINER, jpeg(100, 100, Color.BLUE));
        String newer = uploaded(alice, DAYTONA, png(120, 90));

        mvc.perform(as(get("/api/tryon/photos"), alice, "USER"))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(newer))
                .andExpect(jsonPath("$[0].width").value(120))
                .andExpect(jsonPath("$[0].height").value(90))
                .andExpect(jsonPath("$[0].productId").value(DAYTONA))
                .andExpect(jsonPath("$[0].size").isNumber())
                .andExpect(jsonPath("$[0].createdAt").isString())
                .andExpect(jsonPath("$[1].id").value(older));
        mvc.perform(as(get("/api/tryon/photos"), bob, "USER")).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(as(get("/api/tryon/photos"), admin, "ADMIN")).andExpect(jsonPath("$", hasSize(0)));

        // Someone else's photo looks exactly like a missing one, administrators included.
        for (ResultActions other : List.of(
                mvc.perform(as(get("/api/tryon/photos/" + older + "/image"), bob, "USER").accept(MediaType.IMAGE_JPEG)),
                mvc.perform(as(get("/api/tryon/photos/" + older + "/image"), admin, "ADMIN")),
                mvc.perform(as(delete("/api/tryon/photos/" + older), bob, "USER")),
                mvc.perform(as(delete("/api/tryon/photos/" + older), admin, "ADMIN")),
                mvc.perform(as(get("/api/tryon/photos/" + UUID.randomUUID() + "/image"), bob, "USER")))) {
            other.andExpect(status().isNotFound())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.error").value("Photo not found"))
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }

        assertThat(storedImage(alice, older)).isNotEmpty();
        mvc.perform(as(delete("/api/tryon/photos/" + older), alice, "USER")).andExpect(status().isNoContent());
        mvc.perform(as(get("/api/tryon/photos/" + older + "/image"), alice, "USER")).andExpect(status().isNotFound());
        mvc.perform(as(delete("/api/tryon/photos/" + older), alice, "USER")).andExpect(status().isNotFound());
        mvc.perform(as(get("/api/tryon/photos"), alice, "USER"))
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].id").value(newer));
        assertThat(images.existsById(UUID.fromString(older))).isFalse(); // the bytes went with the photo
        assertThat(images.existsById(UUID.fromString(newer))).isTrue();
    }

    @Test
    void photosNeedASignedInUser() throws Exception {
        mvc.perform(get("/api/tryon/photos")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
        mvc.perform(multipart("/api/tryon/photos").file(new MockMultipartFile("image", "p.jpg", "image/jpeg", jpeg(64, 64, Color.GRAY)))
                .param("productId", SUBMARINER)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/tryon/photos/" + UUID.randomUUID() + "/image")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/tryon/photos/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
        // Identity without the internal token is anonymous; so is a role the gateway never issues.
        mvc.perform(get("/api/tryon/photos").header("X-User-Id", UUID.randomUUID().toString()).header("X-User-Role", "USER"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/tryon/photos").header("X-Internal-Token", TOKEN).header("X-User-Id", UUID.randomUUID().toString())
                .header("X-User-Role", "SUPERUSER")).andExpect(status().isUnauthorized());
        verifyNoInteractions(catalog);
    }

    // ---------- pictures for the tests ----------

    static byte[] jpeg(int width, int height, Color colour) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(colour);
        g.fillRect(0, 0, width, height);
        g.dispose();
        return write(image, "jpg");
    }

    static byte[] png(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(200, 160, 40, 180));
        g.fillOval(0, 0, width, height);
        g.dispose();
        return write(image, "png");
    }

    static byte[] write(BufferedImage image, String format) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(image, format, out)) {
                throw new IllegalStateException("No ImageIO writer for " + format);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** The same JPEG with an EXIF block (APP1) right after its JFIF header, where a camera would put it. */
    static byte[] withExif(byte[] jpeg, String secret) {
        assertThat(jpeg[3]).isEqualTo((byte) 0xE0);
        int afterApp0 = 4 + (((jpeg[4] & 0xFF) << 8) | (jpeg[5] & 0xFF));
        byte[] payload = ("Exif\0\0" + secret).getBytes(StandardCharsets.ISO_8859_1);
        int length = payload.length + 2;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, afterApp0);
        out.write(0xFF);
        out.write(0xE1);
        out.write(length >> 8);
        out.write(length & 0xFF);
        out.write(payload, 0, payload.length);
        out.write(jpeg, afterApp0, jpeg.length - afterApp0);
        return out.toByteArray();
    }

    /** Marker codes of the segments before the image data (SOS). */
    static List<Integer> segments(byte[] jpeg) {
        List<Integer> markers = new java.util.ArrayList<>();
        int i = 2;
        while (i + 4 <= jpeg.length && (jpeg[i] & 0xFF) == 0xFF) {
            int marker = jpeg[i + 1] & 0xFF;
            markers.add(marker);
            if (marker == 0xDA) {
                break;
            }
            i += 2 + (((jpeg[i + 2] & 0xFF) << 8) | (jpeg[i + 3] & 0xFF));
        }
        return markers;
    }

    static byte[] concat(byte[] a, byte[] b) {
        byte[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}
