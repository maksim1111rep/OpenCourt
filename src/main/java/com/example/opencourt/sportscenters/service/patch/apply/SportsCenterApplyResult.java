package com.example.opencourt.sportscenters.service.patch.apply;

import com.example.opencourt.sportscenters.model.SportsCenter;

import java.util.List;

public record SportsCenterApplyResult(SportsCenter sportsCenter, List<String> deletedImageKeys) {
}
