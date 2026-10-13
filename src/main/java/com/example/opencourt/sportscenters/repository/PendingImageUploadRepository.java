package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import org.springframework.data.repository.CrudRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface PendingImageUploadRepository extends CrudRepository<PendingImageUploadEntity, Integer> {

    @Transactional
    void deleteByLoadingImageKey(String loadingImageKey);

    List<PendingImageUploadEntity> findFirst50ByOrderByCreatedAtDesc();
}
