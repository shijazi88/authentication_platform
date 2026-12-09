package com.middleware.platform.unit;

import com.middleware.platform.citizenid.crypto.Totp;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TotpTest {

    /** RFC 6238 Appendix B, SHA-1 key. */
    private static final byte[] RFC_SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    void matchesTheRfc6238TestVectors() {
        assertThat(code8(59)).isEqualTo("94287082");
        assertThat(code8(1111111109)).isEqualTo("07081804");
        assertThat(code8(1111111111)).isEqualTo("14050471");
        assertThat(code8(1234567890)).isEqualTo("89005924");
        assertThat(code8(2000000000)).isEqualTo("69279037");
        assertThat(Totp.code(RFC_SECRET, Totp.step(Instant.ofEpochSecond(59)), 6)).isEqualTo("287082");
    }

    @Test
    void acceptsOneStepEitherSideAndNeverTheSameStepTwice() {
        Instant now = Instant.ofEpochSecond(1_765_270_995L);
        long step = Totp.step(now);
        String current = Totp.code(RFC_SECRET, step, 6);
        String previous = Totp.code(RFC_SECRET, step - 1, 6);
        String twoAgo = Totp.code(RFC_SECRET, step - 2, 6);

        assertThat(Totp.verify(RFC_SECRET, current, now, null)).isEqualTo(step);
        assertThat(Totp.verify(RFC_SECRET, previous, now, null)).isEqualTo(step - 1);
        assertThat(Totp.verify(RFC_SECRET, twoAgo, now, null)).isEqualTo(-1);
        assertThat(Totp.verify(RFC_SECRET, current, now, step)).isEqualTo(-1);       // replay
        assertThat(Totp.verify(RFC_SECRET, "12345", now, null)).isEqualTo(-1);
        assertThat(Totp.verify(RFC_SECRET, "abcdef", now, null)).isEqualTo(-1);
    }

    @Test
    void base32MatchesRfc4648() {
        assertThat(Totp.base32(RFC_SECRET)).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        assertThat(Totp.base32("f".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MY");
        assertThat(Totp.base32("foobar".getBytes(StandardCharsets.US_ASCII))).isEqualTo("MZXW6YTBOI");
    }

    private static String code8(long epochSeconds) {
        return Totp.code(RFC_SECRET, Totp.step(Instant.ofEpochSecond(epochSeconds)), 8);
    }
}
