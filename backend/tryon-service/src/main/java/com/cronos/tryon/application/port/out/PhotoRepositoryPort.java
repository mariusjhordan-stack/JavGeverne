package com.cronos.tryon.application.port.out;

import com.cronos.tryon.domain.model.TryOnPhoto;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Where try-on photos are kept. Every read and delete is scoped to the owner. */
public interface PhotoRepositoryPort {

    /** Newest first. Never reads the image bytes. */
    List<TryOnPhoto> findByOwner(UUID ownerId);

    long countByOwner(UUID ownerId);

    /** Stores the photo and its JPEG together; returns the photo as stored (id and date filled in). */
    TryOnPhoto save(TryOnPhoto photo, byte[] jpeg);

    /** Empty when the photo does not exist or belongs to someone else. */
    Optional<byte[]> findImage(UUID photoId, UUID ownerId);

    /** @return false when the photo does not exist or belongs to someone else. */
    boolean delete(UUID photoId, UUID ownerId);
}
