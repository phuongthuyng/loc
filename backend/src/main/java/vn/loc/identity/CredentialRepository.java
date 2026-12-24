package vn.loc.identity;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface CredentialRepository extends JpaRepository<Credential, UUID> {

    /** Locked, so parallel guesses are counted one by one. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Credential c where c.userId = :userId")
    Optional<Credential> findForUpdate(UUID userId);
}
