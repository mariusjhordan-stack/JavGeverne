package com.cronos.tryon.application.port.in;

import com.cronos.tryon.application.dto.PhotoView;

import java.util.List;
import java.util.UUID;

/** A signed-in customer's own try-on photos. Nobody else, administrators included, can see or remove them. */
public interface TryOnPhotosUseCase {

    /** Keeps the picture (JPEG or PNG) as a clean JPEG with the watch's name and brand. */
    PhotoView save(UUID ownerId, UUID productId, byte[] image);

    /** Newest first. */
    List<PhotoView> list(UUID ownerId);

    /** The stored JPEG. */
    byte[] image(UUID ownerId, UUID photoId);

    void delete(UUID ownerId, UUID photoId);
}
