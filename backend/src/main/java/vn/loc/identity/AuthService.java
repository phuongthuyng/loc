package vn.loc.identity;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.identity.PhoneCodes.Purpose;
import vn.loc.kyc.IdentityCheck;
import vn.loc.kyc.IdentityChecks;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;

@Service
class AuthService {

    record Tokens(String accessToken, String refreshToken, long expiresInSeconds) {
    }

    private final UserRepository users;
    private final CredentialRepository credentials;
    private final SessionRepository sessions;
    private final SignIns signIns;
    private final PinVerifier pins;
    private final PhoneCodes codes;
    private final IdentityChecks identity;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final JwtProperties properties;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final String unusedHash;

    AuthService(UserRepository users, CredentialRepository credentials, SessionRepository sessions, SignIns signIns,
            PinVerifier pins, PhoneCodes codes, IdentityChecks identity, PasswordEncoder encoder, JwtEncoder jwt, JwtProperties properties, ApplicationEventPublisher events,
            TransactionTemplate transaction) {
        this.users = users;
        this.credentials = credentials;
        this.sessions = sessions;
        this.signIns = signIns;
        this.pins = pins;
        this.codes = codes;
        this.identity = identity;
        this.encoder = encoder;
        this.jwt = jwt;
        this.properties = properties;
        this.events = events;
        this.transaction = transaction;
        this.unusedHash = encoder.encode("unused");
    }

    /** @param identityCheckId null when the customer opens the account without showing a card */
    Tokens register(String phoneProof, String fullName, UUID identityCheckId, String pin, Device device, String ip) {
        String phone = codes.owner(phoneProof, Purpose.REGISTER).phone();
        PinRules.check(pin, identityCheckId == null ? null
                : identity.latestWithoutAccount(phone).map(IdentityCheck::birthDate).orElse(null));
        String pinHash = encoder.encode(pin);
        try {
            return transaction.execute(status -> {
                codes.use(phoneProof, Purpose.REGISTER);
                User user = users.saveAndFlush(new User(phone, identityCheckId == null ? fullName.strip() : ""));
                if (identityCheckId != null) {
                    user.identity(User.VERIFIED, identity.claim(identityCheckId, phone, user.id()));
                }
                credentials.saveAndFlush(new Credential(user.id(), pinHash));
                events.publishEvent(new UserRegistered(user.id(), phone));
                return open(user.id(), device, ip, false);
            });
        } catch (DataIntegrityViolationException e) {
            if (users.existsByPhone(phone)) {
                throw new ApiException(HttpStatus.CONFLICT, "phone_taken", "This phone number already has an account");
            }
            throw e;
        }
    }

    Tokens login(String phone, String pin, Device device, String ip) {
        Optional<User> user = users.findByPhone(phone).filter(User::isActive);
        if (user.isEmpty()) {
            // Same work and same answer as a wrong PIN, so nobody can probe which numbers exist.
            encoder.matches(pin, unusedHash);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "wrong_pin", "The PIN is not correct");
        }
        UUID userId = user.get().id();
        try {
            pins.verify(userId, pin);
        } catch (ApiException e) {
            signIns.failed(userId, device, ip, "wrong_pin".equals(e.code()) ? SignIn.Outcome.WRONG_PIN : SignIn.Outcome.REFUSED);
            throw e;
        }
        return transaction.execute(status -> {
            if (device.id() != null) {
                // The app was closed without signing out, so its last session would stay in the list for a month.
                sessions.revokeDevice(userId, device.id(), Instant.now());
            }
            return open(userId, device, ip, false);
        });
    }

    /** For a browser that the customer let in from the app. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Tokens openApproved(UUID userId, Device browser, String ip) {
        return open(userId, browser, ip, true);
    }

    private Tokens open(UUID userId, Device device, String ip, boolean approved) {
        UUID sessionId = UUID.randomUUID();
        signIns.succeeded(userId, sessionId, device, ip, approved);
        return issue(userId, sessionId, device);
    }

    Tokens refresh(String refreshToken) {
        Optional<Tokens> tokens = transaction.execute(status -> rotate(refreshToken));
        return tokens.orElseThrow(() ->
                new ApiException(HttpStatus.UNAUTHORIZED, "session_ended", "Log in again"));
    }

    void logout(String refreshToken) {
        transaction.executeWithoutResult(status -> sessions.findForUpdate(Crypto.sha256(refreshToken))
                .ifPresent(session -> sessions.revokeFamily(session.familyId(), Instant.now())));
    }

    private Optional<Tokens> rotate(String refreshToken) {
        Instant now = Instant.now();
        Session session = sessions.findForUpdate(Crypto.sha256(refreshToken)).orElse(null);
        if (session == null || session.isExpired(now)) {
            return Optional.empty();
        }
        if (session.isRevoked()) {
            // A used token came back: someone else holds a copy, so end the whole session.
            sessions.revokeFamily(session.familyId(), now);
            return Optional.empty();
        }
        if (users.findById(session.userId()).filter(User::isActive).isEmpty()) {
            return Optional.empty();
        }
        session.revoke(now);
        return Optional.of(issue(session.userId(), session.familyId(), session.device()));
    }

    private Tokens issue(UUID userId, UUID familyId, Device device) {
        Instant now = Instant.now();
        String refreshToken = Crypto.randomToken();
        sessions.save(new Session(userId, familyId, device, Crypto.sha256(refreshToken),
                now.plus(properties.refreshTokenTtl())));

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SecurityConfig.ISSUER).subject(userId.toString()).claim("sid", familyId.toString())
                .issuedAt(now).expiresAt(now.plus(properties.accessTokenTtl())).build();
        String accessToken = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new Tokens(accessToken, refreshToken, properties.accessTokenTtl().toSeconds());
    }
}
