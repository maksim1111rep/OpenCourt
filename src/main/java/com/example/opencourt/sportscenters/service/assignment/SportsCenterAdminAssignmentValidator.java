package com.example.opencourt.sportscenters.service.assignment;

import com.example.opencourt.sportscenters.persistence.SportsCenterEntity;
import com.example.opencourt.sportscenters.service.exception.CenterOwnerAdminAssignmentException;
import com.example.opencourt.user.persistence.AppUserEntity;
import org.springframework.stereotype.Component;

@Component
public class SportsCenterAdminAssignmentValidator {

    public void validate(AppUserEntity assignedUser, SportsCenterEntity sportsCenter) {
        if (assignedUser.getId().equals(sportsCenter.getOwnerId())) {
            throw new CenterOwnerAdminAssignmentException();
        }
    }
}
