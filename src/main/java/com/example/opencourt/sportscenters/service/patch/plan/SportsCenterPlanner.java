package com.example.opencourt.sportscenters.service.patch.plan;

import com.example.opencourt.cities.model.City;
import com.example.opencourt.cities.service.CityService;
import com.example.opencourt.sportscenters.controller.request.update.PatchSportsCenterRequest;
import com.example.opencourt.sportscenters.mapper.SportsCenterMapper;
import com.example.opencourt.sportscenters.model.SportsCenter;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import com.example.opencourt.sportscenters.service.exception.SportsCenterNotFoundException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionConflictException;
import com.example.opencourt.sportscenters.service.exception.SportsCenterVersionRequiredException;
import com.example.opencourt.sportscenters.upload.PreparedPhotoMetadata;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class SportsCenterPlanner {

    private final SportsCenterRepository sportsCenterRepository;
    private final SportsCenterMapper sportsCenterMapper;
    private final SportsCenterUpdater sportsCenterUpdater;
    private final CityService cityService;

    public SportsCenterPlanner(SportsCenterRepository sportsCenterRepository, SportsCenterMapper sportsCenterMapper,
                               SportsCenterUpdater sportsCenterUpdater, CityService cityService) {
        this.sportsCenterRepository = sportsCenterRepository;
        this.sportsCenterMapper = sportsCenterMapper;
        this.sportsCenterUpdater = sportsCenterUpdater;
        this.cityService = cityService;
    }

    @Transactional
    public SportsCenter plan(UUID sportsCenterId, PatchSportsCenterRequest patchSportsCenterRequest,
                             Map<UUID, PreparedPhotoMetadata> metadataByTempId, Long expectedVersion) {
        Optional<SportsCenterEntity> optionalSportsCenterEntity = sportsCenterRepository.findByIdForShare(sportsCenterId);
        if (optionalSportsCenterEntity.isEmpty()) {
            throw new SportsCenterNotFoundException(sportsCenterId);
        }
        if (expectedVersion == null) {
            throw new SportsCenterVersionRequiredException();
        }
        SportsCenterEntity currentSportsCenterEntity = optionalSportsCenterEntity.get();
        if (!currentSportsCenterEntity.getVersion().equals(expectedVersion)) {
            throw new SportsCenterVersionConflictException();
        }
        SportsCenter currentSportsCenter = sportsCenterMapper.toModel(currentSportsCenterEntity);
        City city = patchSportsCenterRequest.getCityId().isPresent()
                ? cityService.get(patchSportsCenterRequest.getCityId().getValue()) : currentSportsCenter.city();
        return sportsCenterUpdater.update(currentSportsCenter, patchSportsCenterRequest, city, metadataByTempId);
    }
}
