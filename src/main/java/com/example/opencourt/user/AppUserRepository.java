package com.example.opencourt.user;

import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AppUserRepository extends CrudRepository<AppUserEntity, Long> {

    Optional<AppUserEntity> findByUsername(String username);

    @Query(value = "SELECT * FROM app_users WHERE id = :id FOR SHARE", nativeQuery = true)
    Optional<AppUserEntity> findLockedById(@Param("id") Long id);

    boolean existsByUsername(String username);

    @Query(value = """
            INSERT INTO app_users (username, password_hash, role)
            VALUES (:username, :passwordHash, 'USER')
            ON CONFLICT (username) DO NOTHING
            RETURNING id ;
            """, nativeQuery = true)
    Optional<Long> insertUserIfAbsent(@Param("username") String username,
                                      @Param("passwordHash") String passwordHash);
}
