package com.middleware.platform.unit;

import com.middleware.platform.citizenid.crypto.CidProperties;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.domain.NationalNumbers;
import com.middleware.platform.common.error.ApplicationException;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PepperedHasherTest {

    private static final String PEPPER_A = pepper((byte) 1);
    private static final String PEPPER_B = pepper((byte) 2);

    @Test
    void sameNumberSameHashDifferentPepperDifferentHash() {
        PepperedHasher a = hasher(PEPPER_A);

        String h = a.hash("213274040424");

        assertThat(h).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(a.hash("213274040424")).isEqualTo(h);
        assertThat(a.hash("213274040425")).isNotEqualTo(h);
        assertThat(hasher(PEPPER_B).hash("213274040424")).isNotEqualTo(h);
    }

    @Test
    void dashedAndPlainNumbersFindTheSameCitizen() {
        PepperedHasher a = hasher(PEPPER_A);

        assertThat(a.hash(NationalNumbers.canonical("2132-7404-0424")))
                .isEqualTo(a.hash(NationalNumbers.canonical(" 213274040424 ")));
    }

    @Test
    void nationalNumberMustBeTwelveDigits() {
        assertThatThrownBy(() -> NationalNumbers.canonical("2132-7404-042")).isInstanceOf(ApplicationException.class);
        assertThatThrownBy(() -> NationalNumbers.canonical("2132-7404-04A4")).isInstanceOf(ApplicationException.class);
        assertThatThrownBy(() -> NationalNumbers.canonical(null)).isInstanceOf(ApplicationException.class);
    }

    @Test
    void pepperMustBeConfiguredAndLongEnough() {
        assertThatThrownBy(() -> hasher("").hash("213274040424")).hasMessageContaining("PLATFORM_CID_HASH_PEPPER");
        String shortPepper = Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> hasher(shortPepper)).hasMessageContaining("at least 32 bytes");
    }

    private static PepperedHasher hasher(String pepper) {
        return new PepperedHasher(new CidProperties("env", "env-1", null, pepper, 5));
    }

    private static String pepper(byte fill) {
        byte[] bytes = new byte[32];
        java.util.Arrays.fill(bytes, fill);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
