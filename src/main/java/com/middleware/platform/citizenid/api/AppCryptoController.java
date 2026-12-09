package com.middleware.platform.citizenid.api;

import com.middleware.platform.citizenid.domain.CidAppKey;
import com.middleware.platform.citizenid.dto.AppKeyResponse;
import com.middleware.platform.citizenid.service.CidAppKeyService;
import com.nimbusds.jose.util.JSONObjectUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.text.ParseException;

/** The public key the Yemen ID app encrypts PII to (spec §6). Anonymous. */
@RestController
@RequiredArgsConstructor
public class AppCryptoController {

    private final CidAppKeyService appKeys;

    @GetMapping("/app/v1/crypto/key")
    public AppKeyResponse key() throws ParseException {
        CidAppKey key = appKeys.activeKey();
        return new AppKeyResponse(key.getKid(), "RSA-OAEP-256", "A256GCM", JSONObjectUtils.parse(key.getPublicJwk()));
    }
}
