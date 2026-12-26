package vn.loc.identity;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.kyc.IdentityCheck;
import vn.loc.kyc.IdentityCheck.Status;
import vn.loc.kyc.IdentityCheck.Submission;
import vn.loc.kyc.IdentityChecks;
import vn.loc.kyc.IdentityDecided;

/** What Lộc knows about a customer. Name and card come from the card itself, so only a new check changes them. */
@Service
class Profiles {

    /** @param check the last identity check, null when there was none */
    record Profile(String fullName, String phone, LocalDate birthDate, String cardNumber, String email, String address, boolean verified,
            IdentityCheck check) {
    }

    private final UserRepository users;
    private final IdentityChecks identity;

    Profiles(UserRepository users, IdentityChecks identity) {
        this.users = users;
        this.identity = identity;
    }

    Profile of(UUID userId) {
        User user = users.findById(userId).orElseThrow();
        IdentityCheck check = identity.latestOf(userId).orElse(null);
        return new Profile(user.fullName(), user.phone(), check == null ? null : check.birthDate(), check == null ? null : check.cardNumber(),
                user.email(), user.address() != null || check == null ? user.address() : check.address(), user.isVerified(), check);
    }

    @Transactional
    public Profile change(UUID userId, String email, String address) {
        users.findById(userId).orElseThrow().contact(email, address);
        users.flush();
        return of(userId);
    }

    IdentityCheck check(UUID userId, Submission photos) {
        User user = users.findById(userId).orElseThrow();
        return identity.submit(user.phone(), userId, user.fullName(), photos);
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(IdentityDecided event) {
        users.findById(event.userId()).orElseThrow().identity(event.status() == Status.APPROVED ? User.VERIFIED : event.status().name(), event.fullName());
    }
}
