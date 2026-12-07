package com.platform.modules.platformaccess;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClientPlatformTest {

    private static final String CHROME_DESKTOP =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0 Safari/537.36";
    private static final String CHROME_ANDROID =
        "Mozilla/5.0 (Linux; Android 14; SM-A546E) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0 Mobile Safari/537.36";
    private static final String SAFARI_IPHONE =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1";

    @Test
    void appHeader_winsOverUserAgent() {
        assertThat(ClientPlatform.detect("APP", CHROME_DESKTOP)).isEqualTo(ClientPlatform.APP);
        assertThat(ClientPlatform.detect("app-android", null)).isEqualTo(ClientPlatform.APP);
    }

    @Test
    void oldAppWithoutHeader_detectedByDartUserAgent() {
        assertThat(ClientPlatform.detect(null, "Dart/3.6 (dart:io)")).isEqualTo(ClientPlatform.APP);
    }

    @Test
    void browser_classifiedByUserAgent() {
        assertThat(ClientPlatform.detect(null, CHROME_DESKTOP)).isEqualTo(ClientPlatform.WEB_DESKTOP);
        assertThat(ClientPlatform.detect(null, CHROME_ANDROID)).isEqualTo(ClientPlatform.WEB_MOBILE);
        assertThat(ClientPlatform.detect(null, SAFARI_IPHONE)).isEqualTo(ClientPlatform.WEB_MOBILE);
        assertThat(ClientPlatform.detect(null, null)).isEqualTo(ClientPlatform.WEB_DESKTOP);
    }
}
