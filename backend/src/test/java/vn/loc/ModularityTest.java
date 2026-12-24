package vn.loc;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    void modulesOnlyUseEachOthersPublicTypes() {
        ApplicationModules.of(LocApplication.class).verify();
    }
}
