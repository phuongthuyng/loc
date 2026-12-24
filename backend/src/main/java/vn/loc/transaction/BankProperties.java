package vn.loc.transaction;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("loc.bank")
record BankProperties(
        @NotNull URI baseUrl, @NotNull @Size(min = 32) String callbackSecret,
        @NotNull Duration connectTimeout, @NotNull Duration readTimeout) {
}
