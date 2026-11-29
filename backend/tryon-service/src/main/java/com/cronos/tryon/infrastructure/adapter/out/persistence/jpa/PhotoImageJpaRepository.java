package com.cronos.tryon.infrastructure.adapter.out.persistence.jpa;

import com.cronos.tryon.infrastructure.adapter.out.persistence.entity.PhotoImageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PhotoImageJpaRepository extends JpaRepository<PhotoImageEntity, UUID> {

    @Query("select i.data from PhotoImageEntity i where i.photoId = :photoId and i.photo.ownerId = :ownerId")
    Optional<byte[]> findData(@Param("photoId") UUID photoId, @Param("ownerId") UUID ownerId);

    @Modifying
    @Query("delete from PhotoImageEntity i where i.photoId = :photoId")
    int removeByPhotoId(@Param("photoId") UUID photoId);
}
