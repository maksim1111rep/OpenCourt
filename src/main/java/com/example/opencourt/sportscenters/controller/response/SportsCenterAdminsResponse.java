package com.example.opencourt.sportscenters.controller.response;

import com.example.opencourt.user.controller.response.AppUserResponse;
import org.springframework.data.domain.Page;

public record SportsCenterAdminsResponse(
        Long version,
        Page<AppUserResponse> admins
) {
}
