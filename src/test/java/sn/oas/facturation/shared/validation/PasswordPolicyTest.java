package sn.oas.facturation.shared.validation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PasswordPolicyTest {
    @Test
    void acceptsPasswordAtMinimumLength() {
        assertDoesNotThrow(() -> PasswordPolicy.validate("SecurePass2026!"));
    }

    @Test
    void rejectsPasswordShorterThanMinimum() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PasswordPolicy.validate("Short123!"));
        assertEquals("Le mot de passe doit contenir au moins 15 caractères.", error.getMessage());
    }

    @Test
    void rejectsPasswordsThatWouldBeTruncatedByBcrypt() {
        assertThrows(IllegalArgumentException.class,
                () -> PasswordPolicy.validate("é".repeat(37)));
    }
}
