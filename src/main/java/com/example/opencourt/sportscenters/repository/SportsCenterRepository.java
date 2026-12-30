package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SportsCenterRepository extends CrudRepository<SportsCenterEntity, UUID> {

    @Query(value = "SELECT * FROM sports_center WHERE id = :id FOR SHARE", nativeQuery = true)
    Optional<SportsCenterEntity> findByIdForShare(@Param("id") UUID id);

    @Query(value = "SELECT * FROM sports_center WHERE id = :id AND approved = true FOR SHARE", nativeQuery = true)
    Optional<SportsCenterEntity> findByIdAndApprovedTrueForShare(@Param("id") UUID id);

    @Query(value = "SELECT * FROM sports_center WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<SportsCenterEntity> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = "SELECT * FROM sports_center WHERE id = :id FOR NO KEY UPDATE", nativeQuery = true)
    Optional<SportsCenterEntity> findByIdForNoKeyUpdate(@Param("id") UUID id);

    @Query(value = """
            SELECT sc.*
            FROM sports_center AS sc
            WHERE sc.owner_id = :userId
            ORDER BY sc.id
            FOR UPDATE OF sc
            """, nativeQuery = true)
    List<SportsCenterEntity> findAllByOwnerIdForUpdate(@Param("userId") Long userId);

    @Query(value = """
            SELECT sc.*
            FROM sports_center sc
            WHERE EXISTS (
                SELECT 1
                FROM sports_center_admin AS sca
                WHERE sca.sports_center_id = sc.id AND sca.user_id = :userId
            )
            ORDER BY sc.id
            FOR UPDATE OF sc
            """, nativeQuery = true)
    List<SportsCenterEntity> findAllByAdminIdForUpdate(@Param("userId") Long userId);

    @Query(value = """
                SELECT sc
                FROM SportsCenterEntity sc
                JOIN FETCH sc.city
                WHERE sc.approved = false
            """, countQuery = """
                SELECT COUNT(sc)
                FROM SportsCenterEntity sc
                WHERE sc.approved = false
            """)
    Page<SportsCenterEntity> findAllByApprovedFalse(Pageable pageable);
}
