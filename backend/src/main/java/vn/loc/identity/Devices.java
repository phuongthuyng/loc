package vn.loc.identity;

import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

/** Tells other modules on which device a customer did something. */
@Service
public class Devices {

    private final SessionRepository sessions;

    Devices(SessionRepository sessions) {
        this.sessions = sessions;
    }

    /** Returns null when the device did not give a name. */
    public String nameOf(Jwt user) {
        return sessions.findByFamilyId(UUID.fromString(user.getClaimAsString("sid")), Limit.of(1)).stream()
                .findFirst().map(session -> session.device().name()).orElse(null);
    }
}
