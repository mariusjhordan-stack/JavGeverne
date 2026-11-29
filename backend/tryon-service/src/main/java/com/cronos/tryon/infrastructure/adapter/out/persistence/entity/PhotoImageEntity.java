package com.cronos.tryon.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.*;

import java.util.UUID;

/** The stored JPEG of a photo; its id is the photo's id. */
@Entity
@Table(name = "tryon_photo_images")
public class PhotoImageEntity {

    @Id
    private UUID photoId;

    // The id is taken from this association: column photo_id is both the key and the reference to tryon_photos.
    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "photo_id")
    private PhotoEntity photo;

    // Plain bytea, not @Lob (a large object would be stored apart and need its own cleanup). Declared explicitly because
    // for a large byte[] Hibernate would otherwise ask H2, in the tests, for a BLOB column.
    @Column(name = "data", nullable = false, columnDefinition = "bytea")
    private byte[] data;

    protected PhotoImageEntity() {}

    public PhotoImageEntity(PhotoEntity photo, byte[] data) {
        this.photo = photo;
        this.data = data;
    }

    public UUID getPhotoId() { return photoId; }
    public byte[] getData() { return data; }
}
