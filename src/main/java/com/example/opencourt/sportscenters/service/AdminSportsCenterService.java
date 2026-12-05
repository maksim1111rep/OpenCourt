package com.example.opencourt.sportscenters.service;

import com.example.opencourt.sportscenters.controller.response.PendingSportsCenterResponse;
import com.example.opencourt.sportscenters.mapper.PendingSportsCenterMapper;
import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.repository.SportsCenterRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminSportsCenterService {
    private final SportsCenterRepository sportsCenterRepository;
    private final PendingSportsCenterMapper pendingSportsCenterMapper;

    public AdminSportsCenterService(SportsCenterRepository sportsCenterRepository,
                                   PendingSportsCenterMapper pendingSportsCenterMapper) {
        this.sportsCenterRepository = sportsCenterRepository;
        this.pendingSportsCenterMapper = pendingSportsCenterMapper;
    }

    @Transactional(readOnly = true)
    public Page<PendingSportsCenterResponse> getPendingCenters(int pageNumber, int pageSize) {
        Pageable pageable = PageRequest.of(
                pageNumber, pageSize, Sort.by("name", "id").ascending());
        Page<SportsCenterEntity> page = sportsCenterRepository.findAllByApprovedFalse(pageable);
        return page.map(pendingSportsCenterMapper::toResponse);
    }
}
