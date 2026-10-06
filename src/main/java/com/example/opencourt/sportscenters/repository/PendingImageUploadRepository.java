package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import org.springframework.data.repository.CrudRepository;
import org.springframework.transaction.annotation.Transactional;

public interface PendingImageUploadRepository extends CrudRepository<PendingImageUploadEntity, Integer> {

    @Transactional
    void deleteByLoadingImageKey(String loadingImageKey);
}
