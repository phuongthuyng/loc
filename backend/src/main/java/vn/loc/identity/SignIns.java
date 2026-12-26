package vn.loc.identity;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.identity.SignIn.Answer;
import vn.loc.identity.SignIn.Outcome;
import vn.loc.shared.ApiException;

/** The history of sign-ins, and what happens when a customer does not recognise one. */
@Service
class SignIns {

    private final JdbcClient jdbc;
    private final SessionRepository sessions;
    private final CredentialRepository credentials;
    private final ApplicationEventPublisher events;

    SignIns(JdbcClient jdbc, SessionRepository sessions, CredentialRepository credentials, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.sessions = sessions;
        this.credentials = credentials;
        this.events = events;
    }

    /** @param approved the customer let this device in from the app, so there is nothing to warn about */
    @Transactional(propagation = Propagation.MANDATORY)
    public void succeeded(UUID userId, UUID sessionId, Device device, String ip, boolean approved) {
        boolean isNew = !approved && isNew(userId, device);
        UUID id = insert(userId, sessionId, device, ip, Outcome.OK, isNew);
        if (isNew) {
            events.publishEvent(new NewDeviceSignedIn(userId, id, device.name()));
        }
    }

    @Transactional
    public void failed(UUID userId, Device device, String ip, Outcome outcome) {
        insert(userId, null, device, ip, outcome, false);
    }

    List<SignIn> latest(UUID userId, int limit) {
        return jdbc.sql("""
                SELECT id, session_id, device_name, device_id, ip_address, outcome, new_device, answer, created_at FROM sign_ins
                WHERE user_id = :user ORDER BY created_at DESC LIMIT :limit""")
                .param("user", userId).param("limit", limit).query(SignIn.class).list();
    }

    SignIn get(UUID userId, UUID id) {
        return jdbc.sql("""
                SELECT id, session_id, device_name, device_id, ip_address, outcome, new_device, answer, created_at FROM sign_ins
                WHERE user_id = :user AND id = :id""")
                .param("user", userId).param("id", id).query(SignIn.class).optional().orElseThrow(() ->
                        new ApiException(HttpStatus.NOT_FOUND, "sign_in_not_found", "No sign-in has this id"));
    }

    @Transactional
    public SignIn mine(UUID userId, UUID id) {
        get(userId, id);
        answer(id, Answer.MINE);
        return get(userId, id);
    }

    /** Signs the device out and makes the PIN useless, because whoever used it knows it. */
    @Transactional
    public SignIn notMine(UUID userId, UUID current, UUID id) {
        SignIn signIn = get(userId, id);
        if (signIn.outcome() != Outcome.OK || current.equals(signIn.sessionId())) {
            throw new ApiException(HttpStatus.CONFLICT, "sign_in_is_current", "Only another device can be locked out");
        }
        Instant now = Instant.now();
        sessions.revokeFamilyOf(userId, signIn.sessionId(), now);
        if (signIn.deviceId() != null) {
            sessions.revokeDevice(userId, signIn.deviceId(), now);
        }
        credentials.findForUpdate(userId).orElseThrow().expose();
        answer(id, Answer.NOT_MINE);
        return get(userId, id);
    }

    /** The first device of a customer is not news. A browser is recognised by its name, because it has no id. */
    private boolean isNew(UUID userId, Device device) {
        record Known(int all, int same) {
        }
        Known known = jdbc.sql("""
                SELECT count(*) AS all, count(*) FILTER (WHERE answer IS DISTINCT FROM 'NOT_MINE'
                    AND device_id IS NOT DISTINCT FROM :device AND (:device::uuid IS NOT NULL OR device_name IS NOT DISTINCT FROM :name)) AS same
                FROM sign_ins WHERE user_id = :user AND outcome = 'OK'""")
                .param("device", device.id()).param("name", device.name()).param("user", userId).query(Known.class).single();
        return known.all() > 0 && known.same() == 0;
    }

    private UUID insert(UUID userId, UUID sessionId, Device device, String ip, Outcome outcome, boolean isNew) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO sign_ins (id, user_id, session_id, device_name, device_id, ip_address, outcome, new_device)
                VALUES (:id, :user, :session, :name, :device, :ip, :outcome, :new)""")
                .param("id", id).param("user", userId).param("session", sessionId).param("name", device.name())
                .param("device", device.id()).param("ip", ip).param("outcome", outcome.name()).param("new", isNew).update();
        return id;
    }

    private void answer(UUID id, Answer answer) {
        jdbc.sql("UPDATE sign_ins SET answer = :answer WHERE id = :id").param("answer", answer.name()).param("id", id).update();
    }
}
