package com.procureflow.identity;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.procureflow.identity.application.PasswordPolicy;
import com.procureflow.shared.web.ApiException;
import java.nio.charset.StandardCharsets;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.StringLength;

/**
 * {@link PasswordPolicy} invariants: short passwords are always rejected as
 * weak, passwords over the 72-byte BCrypt ceiling are always rejected as
 * too long, and anything inside both bounds is accepted.
 */
class PasswordPolicyPropertiesTest {

    @Property
    void shortPasswordsAreAlwaysWeak(@ForAll @StringLength(max = 11) String password) {
        assertThatThrownBy(() -> PasswordPolicy.requireValid(password))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "WEAK_PASSWORD");
    }

    @Property
    void passwordsOverTheByteCeilingAreAlwaysTooLong(@ForAll @StringLength(min = 73, max = 200) String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length <= PasswordPolicy.MAX_BYTES) {
            return;
        }
        assertThatThrownBy(() -> PasswordPolicy.requireValid(password))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "PASSWORD_TOO_LONG");
    }

    @Property
    void inBoundsPasswordsAreAccepted(@ForAll @StringLength(min = 12, max = 60) String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > PasswordPolicy.MAX_BYTES) {
            return;
        }
        assertThatCode(() -> PasswordPolicy.requireValid(password)).doesNotThrowAnyException();
    }
}
