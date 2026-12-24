package vn.loc.transaction;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class BankCallbackController {

    private final BankCallbacks callbacks;

    BankCallbackController(BankCallbacks callbacks) {
        this.callbacks = callbacks;
    }

    @PostMapping("/api/v1/callbacks/bank")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void receive(@RequestHeader("X-Timestamp") long timestamp, @RequestHeader("X-Signature") String signature,
            @RequestBody String body) {
        callbacks.receive(timestamp, signature, body);
    }
}
