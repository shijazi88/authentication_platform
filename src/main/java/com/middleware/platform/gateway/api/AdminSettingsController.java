package com.middleware.platform.gateway.api;

import com.middleware.platform.citizenid.config.CidEnrollmentLimits;
import com.middleware.platform.citizenid.service.CidEnrollmentLimitsService;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.middleware.platform.common.settings.PlatformSetting;
import com.middleware.platform.common.settings.PlatformSettingsService;
import com.middleware.platform.common.resilience.ResilienceSettings;
import com.middleware.platform.common.resilience.ResilienceSettingsService;
import com.middleware.platform.device.DevicePolicySettings;
import com.middleware.platform.gateway.imagecheck.ImageValidationSettings;
import com.middleware.platform.gateway.imagecheck.Nfiq2Client;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Runtime platform settings editable by SUPER_ADMIN / PLATFORM_OPS (the
 * /admin/** catch-all in SecurityConfig). Changes take effect within seconds,
 * no redeploy.
 */
@RestController
@RequestMapping("/admin/settings")
@RequiredArgsConstructor
public class AdminSettingsController {

    private final PlatformSettingsService settings;
    private final ResilienceSettingsService resilience;
    private final Nfiq2Client nfiq2Client;
    private final CidEnrollmentLimitsService cidLimits;

    public record SettingEnvelope<T>(T value, String updatedBy, Instant updatedAt) {}

    /** The limits in force plus the server configuration they replace (shown as "default"). */
    public record CidLimitsEnvelope(CidEnrollmentLimits value, CidEnrollmentLimits defaults,
                                    String updatedBy, Instant updatedAt) {}

    @GetMapping("/image-validation")
    public SettingEnvelope<ImageValidationSettings> getImageValidation() {
        ImageValidationSettings v = settings.get(ImageValidationSettings.KEY, ImageValidationSettings.class,
                ImageValidationSettings::defaults).normalized();
        PlatformSetting meta = settings.meta(ImageValidationSettings.KEY);
        return new SettingEnvelope<>(v, meta == null ? null : meta.getUpdatedBy(),
                meta == null ? null : meta.getUpdatedAt());
    }

    @PutMapping("/image-validation")
    public SettingEnvelope<ImageValidationSettings> putImageValidation(
            @Valid @RequestBody ImageValidationSettings req, Authentication auth) {
        String err = req.validationError();
        if (err != null) throw new ApplicationException(ErrorCode.VALIDATION_FAILED, err);
        ImageValidationSettings saved = settings.put(ImageValidationSettings.KEY, req.normalized(), auth.getName());
        PlatformSetting meta = settings.meta(ImageValidationSettings.KEY);
        return new SettingEnvelope<>(saved, meta.getUpdatedBy(), meta.getUpdatedAt());
    }

    /** Live status of the NFIQ 2 quality service (sidecar) for the settings badge / dashboard alert. */
    @GetMapping("/image-validation/quality-service")
    public Nfiq2Client.Health qualityService() {
        return nfiq2Client.health();
    }

    // ── Capture device policy ────────────────────────────────────────────────

    @GetMapping("/device-policy")
    public SettingEnvelope<DevicePolicySettings> getDevicePolicy() {
        DevicePolicySettings v = settings.get(DevicePolicySettings.KEY, DevicePolicySettings.class,
                DevicePolicySettings::defaults).normalized();
        PlatformSetting meta = settings.meta(DevicePolicySettings.KEY);
        return new SettingEnvelope<>(v, meta == null ? null : meta.getUpdatedBy(), meta == null ? null : meta.getUpdatedAt());
    }

    @PutMapping("/device-policy")
    public SettingEnvelope<DevicePolicySettings> putDevicePolicy(@Valid @RequestBody DevicePolicySettings req, Authentication auth) {
        DevicePolicySettings saved = settings.put(DevicePolicySettings.KEY, req.normalized(), auth.getName());
        PlatformSetting meta = settings.meta(DevicePolicySettings.KEY);
        return new SettingEnvelope<>(saved, meta.getUpdatedBy(), meta.getUpdatedAt());
    }

    // ── Service protection (circuit breaker + retry) ─────────────────────────

    @GetMapping("/resilience")
    public SettingEnvelope<ResilienceSettings> getResilience() {
        PlatformSetting meta = settings.meta(ResilienceSettings.KEY);
        return new SettingEnvelope<>(resilience.current(), meta == null ? null : meta.getUpdatedBy(),
                meta == null ? null : meta.getUpdatedAt());
    }

    @PutMapping("/resilience")
    public SettingEnvelope<ResilienceSettings> putResilience(@Valid @RequestBody ResilienceSettings req,
                                                             Authentication auth) {
        String err = req.validationError();
        if (err != null) throw new ApplicationException(ErrorCode.VALIDATION_FAILED, err);
        ResilienceSettings saved = resilience.save(req, auth.getName());
        PlatformSetting meta = settings.meta(ResilienceSettings.KEY);
        return new SettingEnvelope<>(saved, meta.getUpdatedBy(), meta.getUpdatedAt());
    }

    /** Live breaker state per connector. */
    @GetMapping("/resilience/status")
    public List<ResilienceSettingsService.BreakerStatus> resilienceStatus() {
        return resilience.status();
    }

    /** Close an open breaker by hand (e.g. once the provider is confirmed healthy again). */
    @PostMapping("/resilience/reset")
    public List<ResilienceSettingsService.BreakerStatus> resilienceReset(@RequestParam(required = false) String connector) {
        return resilience.reset(connector);
    }

    // ── Yemen ID enrollment limits ───────────────────────────────────────────

    @GetMapping("/cid-enrollment-limits")
    public CidLimitsEnvelope getCidEnrollmentLimits() {
        return cidLimitsEnvelope(cidLimits.current());
    }

    @PutMapping("/cid-enrollment-limits")
    public CidLimitsEnvelope putCidEnrollmentLimits(@Valid @RequestBody CidEnrollmentLimits req, Authentication auth) {
        return cidLimitsEnvelope(cidLimits.save(req, auth.getName()));
    }

    private CidLimitsEnvelope cidLimitsEnvelope(CidEnrollmentLimits value) {
        PlatformSetting meta = settings.meta(CidEnrollmentLimits.KEY);
        return new CidLimitsEnvelope(value, cidLimits.configured(), meta == null ? null : meta.getUpdatedBy(),
                meta == null ? null : meta.getUpdatedAt());
    }
}
