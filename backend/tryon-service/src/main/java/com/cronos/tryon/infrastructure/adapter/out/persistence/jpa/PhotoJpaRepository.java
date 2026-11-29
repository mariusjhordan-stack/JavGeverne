package com.cronos.tryon.infrastructure.adapter.out.persistence.jpa;

import com.cronos.tryon.infrastructure.adapter.out.persistence.entity.PhotoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PhotoJpaRepository extends JpaRepository<PhotoEntity, UUID> {

    List<PhotoEntity> findByOwnerIdOrderByCreatedAtDescIdDesc(UUID ownerId);

    long countByOwnerId(UUID ownerId);

    boolean existsByIdAndOwnerId(UUID id, UUID ownerId);

    @Modifying
    @Query("delete from PhotoEntity p where p.id = :id and p.ownerId = :ownerId")
    int removeOwned(@Param("id") UUID id, @Param("ownerId") UUID ownerId);
}
