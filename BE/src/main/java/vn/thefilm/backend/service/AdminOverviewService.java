package vn.thefilm.backend.service;

import vn.thefilm.backend.dto.AdminOverviewDtos.OverviewDto;

public interface AdminOverviewService {
    OverviewDto overview(Long cinemaId);
}
