package com.platform.shared.security;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TrustedProxyMatcherTest {

    @Test
    void exactIp_matchesOnlyThatIp() {
        TrustedProxyMatcher m = TrustedProxyMatcher.of(List.of("10.0.0.1"));
        assertThat(m.matches("10.0.0.1")).isTrue();
        assertThat(m.matches("10.0.0.2")).isFalse();
    }

    @Test
    void ipv4Cidr_matchesWholeRange() {
        TrustedProxyMatcher m = TrustedProxyMatcher.of(List.of("172.16.0.0/12"));
        assertThat(m.matches("172.16.0.1")).isTrue();
        assertThat(m.matches("172.18.0.3")).isTrue();
        assertThat(m.matches("172.31.255.255")).isTrue();
        assertThat(m.matches("172.32.0.1")).isFalse();
        assertThat(m.matches("8.8.8.8")).isFalse();
    }

    @Test
    void nonByteAlignedPrefix_isRespected() {
        TrustedProxyMatcher m = TrustedProxyMatcher.of(List.of("192.168.1.128/25"));
        assertThat(m.matches("192.168.1.200")).isTrue();
        assertThat(m.matches("192.168.1.100")).isFalse();
    }

    @Test
    void ipv6Cidr_andFamilyMismatch() {
        TrustedProxyMatcher m = TrustedProxyMatcher.of(List.of("fd00::/8"));
        assertThat(m.matches("fd12:3456::1")).isTrue();
        assertThat(m.matches("2001:db8::1")).isFalse();
        assertThat(m.matches("10.0.0.1")).isFalse();
    }

    @Test
    void blankInvalidAndHostnameEntries_areIgnored() {
        TrustedProxyMatcher m = TrustedProxyMatcher.of(
            Arrays.asList("", "  ", null, "cloudflared", "deadbeef", "10.0.0.0/40", "abc/8"));
        assertThat(m.isEmpty()).isTrue();
        assertThat(m.matches("10.0.0.1")).isFalse();
    }

    @Test
    void nonLiteralRemoteAddr_neverMatches() {
        TrustedProxyMatcher m = TrustedProxyMatcher.of(List.of("10.0.0.0/8"));
        assertThat(m.matches("localhost")).isFalse();
        assertThat(m.matches(null)).isFalse();
    }
}
