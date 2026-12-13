package com.medicine.platform.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class JwtAuthenticationFilterTest {

    private final JwtTokenProvider tokens = new JwtTokenProvider("unit-test-only".repeat(4), 120);
    private final SessionRegistry sessions = mock(SessionRegistry.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokens, sessions);

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void eachLoginHasAnIndependentIdAndCarriesTheAccountVersion() throws Exception {
        String first = tokens.generateToken(1L, Role.PATIENT, "患者", 3);
        String second = tokens.generateToken(1L, Role.PATIENT, "患者", 3);
        CurrentUser active = tokens.parse(second);
        assertThat(active.accountVersion()).isEqualTo(3);
        assertThat(active.expiresAt()).isGreaterThan(Instant.now().getEpochSecond());
        assertThat(active.tokenId()).isNotBlank().isNotEqualTo(tokens.parse(first).tokenId());

        when(sessions.isActive(active)).thenReturn(true);
        assertThat(authenticate(second)).isEqualTo(active);
        assertThat(authenticate(first)).isNull();
    }

    @Test
    void oldAccountVersionCannotAuthenticateEvenWithValidSignature() throws Exception {
        when(sessions.isActive(any())).thenAnswer(invocation ->
                invocation.getArgument(0, CurrentUser.class).accountVersion() == 4);
        assertThat(authenticate(tokens.generateToken(1L, Role.PATIENT, "患者", 3))).isNull();
        assertThat(authenticate(tokens.generateToken(1L, Role.PATIENT, "患者", 4))).isNotNull();
    }

    @Test
    void malformedCredentialsDoNotQueryTheRegistry() throws Exception {
        assertThat(authenticate("invalid")).isNull();
        verifyNoInteractions(sessions);
    }

    private Object authenticate(String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {});
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getPrincipal();
    }
}
