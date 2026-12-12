package com.example.opencourt.user.repository;

import com.example.opencourt.user.persistence.AppUsersRoleEntity;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface AppUsersRoleRepository extends Repository<AppUsersRoleEntity, Long> {

    @Query(nativeQuery = true, value = """
            SELECT *
            FROM app_users_role
            WHERE user_id IN :userIds
            """)
    List<AppUsersRoleEntity> findAllRolesByUserIds(@Param("userIds") Collection<Long> userIds);
}
