package sn.oas.facturation.shared.validation;

import java.nio.charset.StandardCharsets;

/** Shared rules for passwords newly set by a user or an administrator. */
public final class PasswordPolicy {
    public static final int MIN_CODE_POINTS = 15;
    public static final int MAX_UTF8_BYTES = 72;

    private PasswordPolicy() { }

    public static void validate(String password) {
        if (password == null || password.codePointCount(0, password.length()) < MIN_CODE_POINTS) {
            throw new IllegalArgumentException("Le mot de passe doit contenir au moins 15 caractères.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_UTF8_BYTES) {
            throw new IllegalArgumentException("Le mot de passe ne peut pas dépasser 72 octets UTF-8.");
        }
    }
}
