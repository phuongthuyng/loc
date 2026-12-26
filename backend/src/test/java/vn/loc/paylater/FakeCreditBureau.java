package vn.loc.paylater;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

@TestComponent
@Primary
public class FakeCreditBureau implements CreditBureau {

    private final Set<String> overdue = ConcurrentHashMap.newKeySet();

    @Override
    public boolean isClean(String cardNumber) {
        return !overdue.contains(cardNumber);
    }

    @Override
    public void reportOverdue(String cardNumber) {
        overdue.add(cardNumber);
    }
}
