package com.middleware.platform.citizenid.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.common.error.ApiError;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.BankFacingMessages;
import com.middleware.platform.common.error.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/**
 * Authenticates device-signed requests to {@code /app/v1/**} (role
 * {@code CID_DEVICE}). Enrollment and the public app key are anonymous and
 * skipped here; they are protected by attestation and the enrollment token.
 */
@Slf4j
@RequiredArgsConstructor
public class CidDeviceAuthFilter extends OncePerRequestFilter {

    /** A consent approval carries an encrypted fingerprint; nginx caps bodies at 5 MB too. */
    private static final int MAX_BODY_BYTES = 5 * 1024 * 1024;

    private final CidSignatureVerifier verifier;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/app/v1/")
                || path.startsWith("/app/v1/enroll/")
                || path.equals("/app/v1/crypto/key");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(CidSignatureVerifier.SCHEME)) {
            chain.doFilter(request, response);   // no credentials → the entry point answers 401
            return;
        }
        CachedBodyRequest cached;
        try {
            cached = new CachedBodyRequest(request, MAX_BODY_BYTES);
        } catch (IOException tooLarge) {
            writeError(response, ErrorCode.VALIDATION_FAILED, "Request body is too large");
            return;
        }
        String path = request.getRequestURI() + (request.getQueryString() != null ? "?" + request.getQueryString() : "");
        try {
            CidPrincipal principal = verifier.verify(header, request.getMethod(), path, cached.body());
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    principal, null, List.of(new SimpleGrantedAuthority("ROLE_CID_DEVICE"))));
        } catch (ApplicationException ex) {
            log.debug("CID request rejected: {}", ex.getMessage());
            writeError(response, ex.getErrorCode(), ex.getMessage());
            return;
        }
        try {
            chain.doFilter(cached, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void writeError(HttpServletResponse response, ErrorCode code, String message) throws IOException {
        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), new ApiError(Instant.now(), code.code(), code.name(),
                BankFacingMessages.forBank(code, message), null, null));
    }
}
