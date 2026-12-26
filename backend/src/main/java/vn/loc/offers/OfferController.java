package vn.loc.offers;

import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class OfferController {

    private final Offers offers;

    OfferController(Offers offers) {
        this.offers = offers;
    }

    @GetMapping("/api/v1/offers")
    Offers.View get(@AuthenticationPrincipal Jwt user) {
        return offers.of(UUID.fromString(user.getSubject()));
    }
}
