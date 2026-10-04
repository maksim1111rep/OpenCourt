package com.example.opencourt.sportscenters.repository;

import com.example.opencourt.sportscenters.persistence.PendingImageUploadEntity;
import org.springframework.data.repository.CrudRepository;

public interface PendingImageUploadRepository extends CrudRepository<PendingImageUploadEntity, Integer> {

    void deleteByLoadingImageKey(String loadingImageKey);
}
