package vn.loc.bank;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import vn.loc.bank.CreditRecordController.Person;

class CreditRecordControllerTest {

    private final CreditRecordController bureau = new CreditRecordController();

    @Test
    void knowsOverdueDebt() {
        assertThat(bureau.search(new Person("079204001183")).overdue()).isTrue();
        Person person = new Person("079204001111");
        assertThat(bureau.search(person).overdue()).isFalse();
        bureau.report(person);
        assertThat(bureau.search(person).overdue()).isTrue();
    }
}
