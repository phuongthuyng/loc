package vn.loc.payee;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.identity.Devices;
import vn.loc.identity.PinVerifier;

@RestController
@RequestMapping("/api/v1")
class RecipientController {

    private static final String BANK = "[A-Z]{2,10}";
    private static final String ACCOUNT_NO = "\\d{6,19}";

    record Owner(String bank, String accountNo, String ownerName) {
    }

    record NewRecipient(@NotNull @Pattern(regexp = BANK) String bank, @NotNull @Pattern(regexp = ACCOUNT_NO) String accountNo,
            @Size(max = 50) String nickname, boolean favourite, @NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    record Change(@Size(max = 50) String nickname, boolean favourite) {
    }

    private final Recipients recipients;
    private final PinVerifier pins;
    private final Devices devices;

    RecipientController(Recipients recipients, PinVerifier pins, Devices devices) {
        this.recipients = recipients;
        this.pins = pins;
        this.devices = devices;
    }

    @GetMapping("/banks/{bank}/accounts/{accountNo}")
    Owner owner(@PathVariable @Pattern(regexp = BANK) String bank, @PathVariable @Pattern(regexp = ACCOUNT_NO) String accountNo) {
        return new Owner(bank, accountNo, recipients.ownerName(bank, accountNo));
    }

    @GetMapping("/recipients")
    List<Recipient> list(@AuthenticationPrincipal Jwt user) {
        return recipients.ofUser(id(user));
    }

    @GetMapping("/recipients/{id}")
    Recipients.Detail get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return recipients.detail(id(user), id);
    }

    @PostMapping("/recipients")
    @ResponseStatus(HttpStatus.CREATED)
    Recipient add(@AuthenticationPrincipal Jwt user, @Valid @RequestBody NewRecipient request) {
        pins.verify(id(user), request.pin());
        String name = recipients.ownerName(request.bank(), request.accountNo());
        return recipients.add(id(user), name, request.bank(), request.accountNo(), text(request.nickname()), request.favourite(),
                devices.nameOf(user));
    }

    @PutMapping("/recipients/{id}")
    Recipient change(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody Change request) {
        return recipients.change(id(user), id, text(request.nickname()), request.favourite(), devices.nameOf(user));
    }

    @DeleteMapping("/recipients/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        recipients.remove(id(user), id);
    }

    private static String text(String typed) {
        return typed == null || typed.isBlank() ? null : typed.strip();
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
