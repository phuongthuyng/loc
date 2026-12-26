package vn.loc.bank;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Stands in for the national credit bureau. People whose card number ends in 83 already have overdue debt. */
@RestController
class CreditRecordController {

    record Person(String cardNumber) {
    }

    record CreditRecord(boolean overdue) {
    }

    private final Set<String> reported = ConcurrentHashMap.newKeySet();

    @PostMapping("/credit-records/search")
    CreditRecord search(@RequestBody Person person) {
        return new CreditRecord(person.cardNumber().endsWith("83") || reported.contains(person.cardNumber()));
    }

    @PostMapping("/credit-records/overdue")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void report(@RequestBody Person person) {
        reported.add(person.cardNumber());
    }
}
