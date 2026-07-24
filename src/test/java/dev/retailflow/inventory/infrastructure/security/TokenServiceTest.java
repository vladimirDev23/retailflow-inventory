package dev.retailflow.inventory.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.retailflow.inventory.infrastructure.config.InventoryProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

class TokenServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

  @Test
  void issuesShortLivedTokenWithNormalizedSortedRoles() {
    JwtEncoder encoder = mock(JwtEncoder.class);
    Jwt jwt = mock(Jwt.class);
    when(jwt.getTokenValue()).thenReturn("signed-token");
    when(encoder.encode(org.mockito.ArgumentMatchers.any())).thenReturn(jwt);
    InventoryProperties properties =
        new InventoryProperties(
            new InventoryProperties.Security(
                "https://retailflow.dev/inventory-test",
                "test-only-secret-with-at-least-32-characters",
                Duration.ofMinutes(15),
                Map.of("manager", "password")),
            new InventoryProperties.Outbox(
                "inventory.events.test", 10, Duration.ofSeconds(2), false),
            new InventoryProperties.Reservations(
                Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofSeconds(30)));
    TokenService service = new TokenService(encoder, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    UsernamePasswordAuthenticationToken authentication =
        UsernamePasswordAuthenticationToken.authenticated(
            "manager",
            "ignored",
            List.of(
                new SimpleGrantedAuthority("ROLE_MANAGER"),
                new SimpleGrantedAuthority("ROLE_ADMIN")));

    TokenService.IssuedToken token = service.issue(authentication);

    assertThat(token.value()).isEqualTo("signed-token");
    assertThat(token.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
    ArgumentCaptor<JwtEncoderParameters> parameters =
        ArgumentCaptor.forClass(JwtEncoderParameters.class);
    verify(encoder).encode(parameters.capture());
    assertThat(parameters.getValue().getClaims().getSubject()).isEqualTo("manager");
    assertThat(parameters.getValue().getClaims().getIssuer())
        .hasToString("https://retailflow.dev/inventory-test");
    assertThat(parameters.getValue().getClaims().getClaimAsStringList("roles"))
        .containsExactly("ADMIN", "MANAGER");
  }
}
