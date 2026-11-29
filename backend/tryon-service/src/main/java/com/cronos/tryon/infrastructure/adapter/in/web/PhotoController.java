package com.cronos.tryon.infrastructure.adapter.in.web;

import com.cronos.tryon.application.dto.PhotoView;
import com.cronos.tryon.application.port.in.TryOnPhotosUseCase;
import com.cronos.tryon.infrastructure.security.RequestUser;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * The signed-in customer's own try-on photos. Uploads are capped by spring.servlet.multipart (413 IMAGE_TOO_LARGE);
 * the declared file name and content type are ignored, the service looks at the bytes.
 */
@RestController
@RequestMapping("/api/tryon/photos")
public class PhotoController {

    private final TryOnPhotosUseCase photos;

    public PhotoController(TryOnPhotosUseCase photos) {
        this.photos = photos;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PhotoView save(@AuthenticationPrincipal RequestUser user, @RequestPart("image") MultipartFile image,
                          @RequestParam("productId") UUID productId) throws IOException {
        return photos.save(user.id(), productId, image.getBytes());
    }

    @GetMapping
    public List<PhotoView> list(@AuthenticationPrincipal RequestUser user) {
        return photos.list(user.id());
    }

    /** Private to the owner's browser; nosniff so the bytes are only ever treated as a JPEG. */
    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> image(@AuthenticationPrincipal RequestUser user, @PathVariable UUID id) {
        byte[] jpeg = photos.image(user.id(), id);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=86400")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"cronos-tryon-" + id + ".jpg\"")
                .body(jpeg);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal RequestUser user, @PathVariable UUID id) {
        photos.delete(user.id(), id);
        return ResponseEntity.noContent().build();
    }
}
