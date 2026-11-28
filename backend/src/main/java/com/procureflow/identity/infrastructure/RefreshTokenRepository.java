package com.procureflow.identity.infrastructure;

import com.procureflow.identity.domain.RefreshToken;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

/** Persistence adapter for refresh tokens. Used only by the identity module. */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    /**
     * Row lock: rotation is read-then-write, so two concurrent refreshes of
     * the same token must serialize. The second one then sees revoked=true
     * and triggers the theft response instead of minting a parallel chain.
     */
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    List<RefreshToken> findAllByUser_IdAndRevokedFalse(UUID userId);
}
