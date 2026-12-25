package vn.loc.staff;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("loc.staff")
record StaffProperties(@NotNull Duration sessionTtl, @NotNull Duration idleTimeout, @NotNull Duration setupTtl,
        boolean secureCookie) {
}
