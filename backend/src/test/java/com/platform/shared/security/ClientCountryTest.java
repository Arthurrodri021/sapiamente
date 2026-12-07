package com.platform.shared.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientCountryTest {

    @Test
    void readsAndNormalizesCloudflareHeader() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader(ClientCountry.HEADER, " br ");
        assertThat(ClientCountry.from(req)).isEqualTo("BR");
    }

    @Test
    void unknownTorInvalidOrMissingBecomeNull() {
        assertThat(ClientCountry.normalize("XX")).isNull();
        assertThat(ClientCountry.normalize("T1")).isNull();
        assertThat(ClientCountry.normalize("BRA")).isNull();
        assertThat(ClientCountry.normalize("")).isNull();
        assertThat(ClientCountry.normalize(null)).isNull();
        assertThat(ClientCountry.from(new MockHttpServletRequest())).isNull();
        assertThat(ClientCountry.from(null)).isNull();
    }
}
