package vn.loc.bank;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("bank")
record BankProperties(URI callbackUrl, URI cardUrl, String callbackSecret, Duration callbackDelay, Duration hangTime, Path dataFile) {
}
