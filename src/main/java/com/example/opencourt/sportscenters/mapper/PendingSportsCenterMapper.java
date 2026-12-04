package com.example.opencourt.sportscenters.mapper;

import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import org.springframework.stereotype.Component;

@Component
public class PendingSportsCenterMapper {

    public PendingSportsCenterResponse toResponse(SportsCenterEntity entity) {
        return new PendingSportsCenterResponse(entity.getId(), entity.getName(), entity.getCity(),
                entity.getAddress(), entity.getPhone(), entity.getOwnerId());
    }
}
