package com.middleware.platform.citizenid.api;

import com.middleware.platform.citizenid.dto.PushTokenRequest;
import com.middleware.platform.citizenid.security.CidPrincipal;
import com.middleware.platform.citizenid.service.CidDeviceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Device actions for an enrolled app; every request is device-signed (CID-Sig). */
@RestController
@RequestMapping("/app/v1/device")
@RequiredArgsConstructor
public class AppDeviceController {

    private final CidDeviceService devices;

    @PutMapping("/push-token")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pushToken(@AuthenticationPrincipal CidPrincipal principal, @Valid @RequestBody PushTokenRequest body) {
        devices.updatePushToken(principal, body);
    }
}
