package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.config.CidEnrollmentLimits;
import com.middleware.platform.citizenid.config.CidEnrollmentProperties;
import com.middleware.platform.common.settings.PlatformSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** The enrollment limits in force: the admin's saved values, else the server configuration. */
@Service
@RequiredArgsConstructor
public class CidEnrollmentLimitsService {

    private final PlatformSettingsService settings;
    private final CidEnrollmentProperties props;

    public CidEnrollmentLimits current() {
        return settings.get(CidEnrollmentLimits.KEY, CidEnrollmentLimits.class, this::configured);
    }

    /** What applies when nothing was saved (application.yml / environment). */
    public CidEnrollmentLimits configured() {
        return CidEnrollmentLimits.from(props);
    }

    public CidEnrollmentLimits save(CidEnrollmentLimits limits, String updatedBy) {
        return settings.put(CidEnrollmentLimits.KEY, limits, updatedBy);
    }
}
