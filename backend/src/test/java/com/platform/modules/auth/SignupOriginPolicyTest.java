package com.platform.modules.auth;

import com.platform.modules.auth.dto.SignupOrigin;
import com.platform.shared.entity.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SignupOriginPolicyTest {

    @Test
    void truncatesAndStripsControlChars() {
        User u = new User();
        SignupOriginPolicy.applyTo(u, new SignupOrigin("a".repeat(300), "\n\t", "camp\u0000anha", null));
        assertThat(u.getSignupSource()).hasSize(100);
        assertThat(u.getSignupMedium()).isNull();
        assertThat(u.getSignupCampaign()).isEqualTo("campanha");
        assertThat(u.getSignupReferrer()).isNull();
    }

    @Test
    void referrerKeepsOnlyHost() {
        assertThat(SignupOriginPolicy.referrerHost("https://WWW.Instagram.com/p/abc?x=1")).isEqualTo("instagram.com");
        assertThat(SignupOriginPolicy.referrerHost("l.facebook.com/l.php")).isEqualTo("l.facebook.com");
        assertThat(SignupOriginPolicy.referrerHost("::nao é url::")).isNull();
        assertThat(SignupOriginPolicy.referrerHost("  ")).isNull();
    }

    @Test
    void nullOriginLeavesUserUntouched() {
        User u = new User();
        SignupOriginPolicy.applyTo(u, null);
        assertThat(u.getSignupSource()).isNull();
    }
}
