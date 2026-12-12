package com.example.opencourt.user.repository;

import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends CrudRepository<AppUserEntity, Long> {

    Optional<AppUserEntity> findByUsername(String username);

    @Query(value = "SELECT * FROM app_users WHERE username = :username FOR SHARE", nativeQuery = true)
    Optional<AppUserEntity> findByUsernameForShare(@Param("username") String username);

    @Query(value = "SELECT * FROM app_users WHERE id = :id FOR SHARE", nativeQuery = true)
    Optional<AppUserEntity> findByIdForShare(@Param("id") Long id);

    @Query(value = "SELECT * FROM app_users WHERE id = :id FOR NO KEY UPDATE", nativeQuery = true)
    Optional<AppUserEntity> findByIdForNoKeyUpdate(@Param("id") Long id);

    boolean existsByUsername(String username);

    @Query(value = """
            WITH inserted_user AS (
                INSERT INTO app_users (username, password_hash)
                VALUES (:username, :passwordHash)
                ON CONFLICT (username) DO NOTHING
                RETURNING id
            )
            INSERT INTO app_users_role (user_id, role)
            SELECT id, 'USER' FROM inserted_user
            RETURNING user_id
            """, nativeQuery = true)
    Optional<Long> insertUserIfAbsent(@Param("username") String username,
                                      @Param("passwordHash") String passwordHash);

    @Query(nativeQuery = true, value = """
            SELECT au.*
            FROM app_users AS au INNER JOIN sports_center_admin AS sca ON au.id = sca.user_id
            WHERE sca.sports_center_id = :sportsCenterId
            ORDER BY LOWER(au.username), au.id
            """, countQuery = """
            SELECT COUNT(au.*)
            FROM app_users AS au INNER JOIN sports_center_admin AS sca ON au.id = sca.user_id
            WHERE sca.sports_center_id = :sportsCenterId
            """)
    Page<AppUserEntity> findAllAdminsBySportsCenterId(@Param("sportsCenterId") UUID sportsCenterId, Pageable pageable);
}
