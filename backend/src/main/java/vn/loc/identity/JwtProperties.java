package vn.loc.identity;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("loc.jwt")
record JwtProperties(
        @NotNull @Size(min = 32) String secret, @NotNull Duration accessTokenTtl, @NotNull Duration refreshTokenTtl) {
}
