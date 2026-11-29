package com.cronos.tryon.infrastructure.adapter.out.persistence;

import com.cronos.tryon.application.port.out.PhotoRepositoryPort;
import com.cronos.tryon.domain.model.TryOnPhoto;
import com.cronos.tryon.infrastructure.adapter.out.persistence.entity.PhotoEntity;
import com.cronos.tryon.infrastructure.adapter.out.persistence.entity.PhotoImageEntity;
import com.cronos.tryon.infrastructure.adapter.out.persistence.jpa.PhotoImageJpaRepository;
import com.cronos.tryon.infrastructure.adapter.out.persistence.jpa.PhotoJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
class PhotoPersistenceAdapter implements PhotoRepositoryPort {

    private final PhotoJpaRepository photos;
    private final PhotoImageJpaRepository images;

    PhotoPersistenceAdapter(PhotoJpaRepository photos, PhotoImageJpaRepository images) {
        this.photos = photos;
        this.images = images;
    }

    @Override
    public List<TryOnPhoto> findByOwner(UUID ownerId) {
        return photos.findByOwnerIdOrderByCreatedAtDescIdDesc(ownerId).stream().map(PhotoPersistenceAdapter::toDomain).toList();
    }

    @Override
    public long countByOwner(UUID ownerId) {
        return photos.countByOwnerId(ownerId);
    }

    /** Its own transaction: the upload use case deliberately runs without one, yet both rows must be written or neither. */
    @Override
    @Transactional
    public TryOnPhoto save(TryOnPhoto photo, byte[] jpeg) {
        PhotoEntity saved = photos.save(new PhotoEntity(photo.ownerId(), photo.productId(), photo.productName(),
                photo.brandName(), photo.width(), photo.height(), photo.size()));
        images.save(new PhotoImageEntity(saved, jpeg));
        return toDomain(saved);
    }

    @Override
    public Optional<byte[]> findImage(UUID photoId, UUID ownerId) {
        return images.findData(photoId, ownerId);
    }

    /** The image goes first: it references the photo row. */
    @Override
    public boolean delete(UUID photoId, UUID ownerId) {
        if (!photos.existsByIdAndOwnerId(photoId, ownerId)) {
            return false;
        }
        images.removeByPhotoId(photoId);
        return photos.removeOwned(photoId, ownerId) > 0;
    }

    private static TryOnPhoto toDomain(PhotoEntity e) {
        return new TryOnPhoto(e.getId(), e.getOwnerId(), e.getProductId(), e.getProductName(), e.getBrandName(),
                e.getWidth(), e.getHeight(), e.getSizeBytes(), e.getCreatedAt());
    }
}
