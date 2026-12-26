package vn.loc.wallet;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.bank.BankLinks;

/** Stands in for the message that the other bank sends to the customer's phone. */
@RestController
@ConditionalOnBooleanProperty("loc.demo.enabled")
class DemoLinkController {

    record Code(String code) {
    }

    private final LinkedBanks banks;
    private final BankLinks links;

    DemoLinkController(LinkedBanks banks, BankLinks links) {
        this.banks = banks;
        this.links = links;
    }

    @GetMapping("/api/v1/wallet/banks/{id}/demo-code")
    Code code(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return new Code(links.demoCode(banks.pending(UUID.fromString(user.getSubject()), id).providerRef()));
    }
}
