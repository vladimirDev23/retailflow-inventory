package dev.retailflow.inventory.infrastructure.security;

import dev.retailflow.inventory.infrastructure.config.InventoryProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class TokenService {

    private final JwtEncoder jwtEncoder;
    private final InventoryProperties properties;
    private final Clock clock;

    public TokenService(
            JwtEncoder jwtEncoder, InventoryProperties properties, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    public IssuedToken issue(Authentication authentication) {
        Instant issuedAt = Instant.now(clock);
        Instant expiresAt = issuedAt.plus(properties.security().tokenTtl());
        List<String> roles =
                authentication.getAuthorities().stream()
                        .map(authority -> authority.getAuthority().replaceFirst("^ROLE_", ""))
                        .sorted()
                        .toList();
        JwtClaimsSet claims =
                JwtClaimsSet.builder()
                        .issuer(properties.security().issuer())
                        .issuedAt(issuedAt)
                        .expiresAt(expiresAt)
                        .subject(authentication.getName())
                        .claim("roles", roles)
                        .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String value =
                jwtEncoder
                        .encode(JwtEncoderParameters.from(header, claims))
                        .getTokenValue();
        return new IssuedToken(value, expiresAt);
    }

    public record IssuedToken(String value, Instant expiresAt) {}
}

