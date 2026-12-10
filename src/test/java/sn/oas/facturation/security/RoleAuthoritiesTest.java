package sn.oas.facturation.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoleAuthoritiesTest {
    @Test
    void roleNamesUseOneCanonicalAuthorityPrefix() {
        assertEquals("ROLE_AGENT", RoleAuthorities.forRole("AGENT"));
        assertEquals("ROLE_AGENT", RoleAuthorities.forRole("ROLE_AGENT"));
        assertThrows(IllegalArgumentException.class, () -> RoleAuthorities.forRole(" "));
    }

    @Test
    void roleChecksAcceptOnlyCanonicalRoleAuthorities() {
        var canonical = new TestingAuthenticationToken("user", "n/a",
                List.of(new SimpleGrantedAuthority("ROLE_CLIENT")));
        var legacyBareAuthority = new TestingAuthenticationToken("user", "n/a",
                List.of(new SimpleGrantedAuthority("CLIENT")));

        assertTrue(RoleAuthorities.hasRole(canonical, "CLIENT"));
        assertTrue(RoleAuthorities.hasAnyRole(canonical, List.of("AGENT", "CLIENT")));
        assertFalse(RoleAuthorities.hasRole(legacyBareAuthority, "CLIENT"));
        assertFalse(RoleAuthorities.hasRole(null, "CLIENT"));
    }
}
