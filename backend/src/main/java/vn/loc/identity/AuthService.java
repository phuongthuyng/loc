package vn.loc.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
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
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.shared.ApiException;

@Service
class AuthService {

    record Tokens(String accessToken, String refreshToken, long expiresInSeconds) {
    }

    private final UserRepository users;
    private final CredentialRepository credentials;
    private final SessionRepository sessions;
    private final PinVerifier pins;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final JwtProperties properties;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final SecureRandom random = new SecureRandom();
    private final String unusedHash;

    AuthService(UserRepository users, CredentialRepository credentials, SessionRepository sessions, PinVerifier pins,
            PasswordEncoder encoder, JwtEncoder jwt, JwtProperties properties, ApplicationEventPublisher events,
            TransactionTemplate transaction) {
        this.users = users;
        this.credentials = credentials;
        this.sessions = sessions;
        this.pins = pins;
        this.encoder = encoder;
        this.jwt = jwt;
        this.properties = properties;
        this.events = events;
        this.transaction = transaction;
        this.unusedHash = encoder.encode("unused");
    }

    Tokens register(String phone, String fullName, String pin) {
        String pinHash = encoder.encode(pin);
        try {
            return transaction.execute(status -> {
                User user = users.saveAndFlush(new User(phone, fullName));
                credentials.saveAndFlush(new Credential(user.id(), pinHash));
                events.publishEvent(new UserRegistered(user.id(), phone));
                return issue(user.id(), UUID.randomUUID());
            });
        } catch (DataIntegrityViolationException e) {
            if (users.existsByPhone(phone)) {
                throw new ApiException(HttpStatus.CONFLICT, "PHONE_TAKEN", "This phone number already has an account");
            }
            throw e;
        }
    }

    Tokens login(String phone, String pin) {
        Optional<User> user = users.findByPhone(phone).filter(User::isActive);
        if (user.isEmpty()) {
            // Same work and same answer as a wrong PIN, so nobody can probe which numbers exist.
            encoder.matches(pin, unusedHash);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "WRONG_PIN", "The PIN is not correct");
        }
        UUID userId = user.get().id();
        pins.verify(userId, pin);
        return transaction.execute(status -> issue(userId, UUID.randomUUID()));
    }

    Tokens refresh(String refreshToken) {
        Optional<Tokens> tokens = transaction.execute(status -> rotate(refreshToken));
        return tokens.orElseThrow(() ->
                new ApiException(HttpStatus.UNAUTHORIZED, "SESSION_ENDED", "Log in again"));
    }

    void logout(String refreshToken) {
        transaction.executeWithoutResult(status -> sessions.findForUpdate(hash(refreshToken))
                .ifPresent(session -> sessions.revokeFamily(session.familyId(), Instant.now())));
    }

    private Optional<Tokens> rotate(String refreshToken) {
        Instant now = Instant.now();
        Session session = sessions.findForUpdate(hash(refreshToken)).orElse(null);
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
        return Optional.of(issue(session.userId(), session.familyId()));
    }

    private Tokens issue(UUID userId, UUID familyId) {
        Instant now = Instant.now();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.save(new Session(userId, familyId, hash(refreshToken), now.plus(properties.refreshTokenTtl())));

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SecurityConfig.ISSUER).subject(userId.toString()).claim("sid", familyId.toString())
                .issuedAt(now).expiresAt(now.plus(properties.accessTokenTtl())).build();
        String accessToken = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new Tokens(accessToken, refreshToken, properties.accessTokenTtl().toSeconds());
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
