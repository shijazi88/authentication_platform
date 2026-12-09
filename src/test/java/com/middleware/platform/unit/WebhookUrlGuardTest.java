package com.middleware.platform.unit;

import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.webhook.service.WebhookProperties;
import com.middleware.platform.webhook.service.WebhookUrlGuard;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookUrlGuardTest {

    private final WebhookUrlGuard strict = new WebhookUrlGuard(new WebhookProperties(null, null, null, null, null));

    @ParameterizedTest
    @ValueSource(strings = {
            "https://10.10.9.23/ords/rest",          // the MOI backend over the VPN
            "https://127.0.0.1/hook",
            "https://169.254.169.254/metadata/v1",  // cloud metadata service
            "https://192.168.1.10/hook",
            "https://172.18.0.5:8080/admin",        // the Docker network
            "https://100.64.0.1/hook",
            "https://0.0.0.0/hook",
            "https://[::1]/hook",
            "https://[fd00::1]/hook",
            "https://[::ffff:10.0.0.1]/hook",
            "http://8.8.8.8/hook",                  // not https
            "https://user:pw@8.8.8.8/hook",
            "ftp://8.8.8.8/hook",
            "not a url"
    })
    void refusesAnythingButAPublicHttpsAddress(String url) {
        assertThatThrownBy(() -> strict.check(url)).isInstanceOf(ApplicationException.class);
    }

    @Test
    void acceptsAPublicHttpsAddress() {
        assertThat(strict.check("https://8.8.8.8/motabiq/events").getHost()).isEqualTo("8.8.8.8");
    }

    @Test
    void devSettingsAllowALocalReceiver() {
        WebhookUrlGuard dev = new WebhookUrlGuard(new WebhookProperties(false, true, null, null, null));
        assertThat(dev.check("http://127.0.0.1:9000/hook").getPort()).isEqualTo(9000);
    }
}
