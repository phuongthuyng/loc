package vn.loc.bank;

import java.security.SecureRandom;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lets the owner of an account allow Lộc to use it. Numbers that end in 00 do not exist and those that end in 99 belong to
 * somebody else.
 */
@RestController
@RequestMapping("/account-links")
class AccountLinkController {

    record LinkRequest(String bank, String accountNo, String ownerName) {
    }

    record Link(String reference) {
    }

    record Code(String code) {
    }

    private final Map<String, String> codes = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Link start(@RequestBody LinkRequest request) {
        if (request.accountNo().endsWith("00")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (request.accountNo().endsWith("99")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        String reference = "LNK" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        codes.put(reference, "%06d".formatted(random.nextInt(1_000_000)));
        return new Link(reference);
    }

    @PostMapping("/{reference}/confirmation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(@PathVariable String reference, @RequestBody Code code) {
        if (!code(reference).code().equals(code.code())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT);
        }
    }

    /** Stands in for the text message to the owner. */
    @GetMapping("/{reference}/code")
    Code code(@PathVariable String reference) {
        String code = codes.get(reference);
        if (code == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return new Code(code);
    }
}
