package com.assetpulse.repository;

import com.assetpulse.model.Asset;
import com.assetpulse.model.AssetStatus;
import com.assetpulse.model.AssetType;
import com.assetpulse.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AssetRepository extends JpaRepository<Asset, Long> {
    Optional<Asset> findByAssetTag(String assetTag);
    boolean existsByAssetTag(String assetTag);
    List<Asset> findByAssignedTo(User user);
    List<Asset> findByWarrantyExpiryLessThanEqualAndStatusNot(LocalDate date, AssetStatus status);
    List<Asset> findByLicenceExpiryLessThanEqualAndStatusNot(LocalDate date, AssetStatus status);

    @Query("""
            SELECT a FROM Asset a
            WHERE (:status IS NULL OR a.status = :status)
              AND (:type IS NULL OR a.type = :type)
              AND (:q IS NULL OR LOWER(a.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(a.assetTag) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(a.serialNumber) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Asset> search(@Param("status") AssetStatus status,
                       @Param("type") AssetType type,
                       @Param("q") String q,
                       Pageable pageable);
}
