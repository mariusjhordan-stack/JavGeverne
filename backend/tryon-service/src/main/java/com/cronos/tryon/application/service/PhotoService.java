package com.cronos.tryon.application.service;

import com.cronos.tryon.application.dto.PhotoView;
import com.cronos.tryon.application.port.in.TryOnPhotosUseCase;
import com.cronos.tryon.application.port.out.CatalogPort;
import com.cronos.tryon.application.port.out.CatalogProduct;
import com.cronos.tryon.application.port.out.EncodedImage;
import com.cronos.tryon.application.port.out.ImagePort;
import com.cronos.tryon.application.port.out.ImageSize;
import com.cronos.tryon.application.port.out.PhotoRepositoryPort;
import com.cronos.tryon.domain.exception.TryOnException;
import com.cronos.tryon.domain.model.ImageFormat;
import com.cronos.tryon.domain.model.PhotoRules;
import com.cronos.tryon.domain.model.TryOnPhoto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class PhotoService implements TryOnPhotosUseCase {

    private final PhotoRepositoryPort photos;
    private final CatalogPort catalog;
    private final ImagePort images;

    public PhotoService(PhotoRepositoryPort photos, CatalogPort catalog, ImagePort images) {
        this.photos = photos;
        this.catalog = catalog;
        this.images = images;
    }

    /**
     * Cheap checks first (format, size from the header, quota), the expensive decode last. Not transactional on purpose:
     * no database connection is held while the catalogue answers or the picture is decoded; the repository stores the
     * photo and its JPEG in one transaction of its own.
     */
    @Override
    public PhotoView save(UUID ownerId, UUID productId, byte[] image) {
        ImageFormat format = ImageFormat.detect(image)
                .orElseThrow(() -> PhotoRules.invalidImage("Only JPEG and PNG images are accepted"));
        ImageSize size = images.readSize(image, format).orElseThrow(PhotoService::unreadable);
        PhotoRules.checkSize(size.width(), size.height());
        ensureRoom(ownerId);
        CatalogProduct product = catalog.findProduct(productId).orElseThrow(() -> TryOnException.notFound("Product"));
        // Always re-encoded, even a small JPEG: that is what drops EXIF and GPS data from the customer's file.
        EncodedImage jpeg = images.toJpeg(image, format, PhotoRules.STORED_MAX_SIDE, PhotoRules.JPEG_QUALITY)
                .orElseThrow(PhotoService::unreadable);
        ensureRoom(ownerId); // again: another upload of the same customer may have finished meanwhile
        TryOnPhoto photo = new TryOnPhoto(null, ownerId, productId, product.name(), product.brandName(),
                jpeg.width(), jpeg.height(), jpeg.data().length, null);
        return PhotoView.of(photos.save(photo, jpeg.data()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PhotoView> list(UUID ownerId) {
        return photos.findByOwner(ownerId).stream().map(PhotoView::of).toList();
    }

    /** Someone else's photo answers exactly like a missing one, so an id reveals nothing. */
    @Override
    @Transactional(readOnly = true)
    public byte[] image(UUID ownerId, UUID photoId) {
        return photos.findImage(photoId, ownerId).orElseThrow(() -> TryOnException.notFound("Photo"));
    }

    @Override
    @Transactional
    public void delete(UUID ownerId, UUID photoId) {
        if (!photos.delete(photoId, ownerId)) {
            throw TryOnException.notFound("Photo");
        }
    }

    private void ensureRoom(UUID ownerId) {
        if (photos.countByOwner(ownerId) >= PhotoRules.MAX_PHOTOS_PER_USER) {
            throw TryOnException.conflict("TOO_MANY_PHOTOS",
                    "You can keep up to " + PhotoRules.MAX_PHOTOS_PER_USER + " try-on photos; delete one first");
        }
    }

    private static TryOnException unreadable() {
        return PhotoRules.invalidImage("The image could not be read");
    }
}
