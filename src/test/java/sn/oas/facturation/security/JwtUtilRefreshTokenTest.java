package sn.oas.facturation.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class JwtUtilRefreshTokenTest {

    @Test
    void refreshTokenCarriesDistinctSessionAndFamilyClaims() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "jwtSecret", "test-jwt-secret-key-minimum-32-characters-long");
        ReflectionTestUtils.setField(jwtUtil, "jwtExpirationMs", 60_000L);
        ReflectionTestUtils.setField(jwtUtil, "jwtRefreshExpirationMs", 604_800_000L);
        jwtUtil.init();

        String refresh = jwtUtil.generateRefreshToken("agent@oas.sn", "token-id", "family-id");

        assertTrue(jwtUtil.isRefreshToken(refresh));
        assertFalse(jwtUtil.isAccessToken(refresh));
        assertEquals("token-id", jwtUtil.getRefreshTokenId(refresh));
        assertEquals("family-id", jwtUtil.getRefreshTokenFamilyId(refresh));
        assertEquals("agent@oas.sn", jwtUtil.getUsernameFromToken(refresh));
    }
}
