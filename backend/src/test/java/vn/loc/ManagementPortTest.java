package vn.loc;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.test.web.servlet.client.RestTestClient;

class ManagementPortTest extends IntegrationTest {

    @LocalManagementPort
    private int managementPort;

    @Test
    void healthAndMetricsAreOnlyOnTheManagementPort() {
        var management = RestTestClient.bindToServer().baseUrl("http://localhost:" + managementPort).build();

        management.get().uri("/actuator/health/readiness").exchange().expectStatus().isOk();
        management.get().uri("/actuator/prometheus").exchange().expectStatus().isOk();
        http().get().uri("/actuator/prometheus").exchange().expectStatus().isUnauthorized();
    }
}
