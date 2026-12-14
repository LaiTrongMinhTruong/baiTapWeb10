package vn.iotstar.baitapweb10.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.iotstar.baitapweb10.entity.RefreshToken;
import vn.iotstar.baitapweb10.entity.RevokeReason;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    @Query("SELECT rt FROM RefreshToken rt JOIN FETCH rt.user WHERE rt.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashWithUser(@Param("tokenHash") String tokenHash);

    @Query("""
            SELECT rt FROM RefreshToken rt
            WHERE rt.user.id = :userId
              AND rt.revokedAt IS NULL
              AND rt.expiresAt > :now
            ORDER BY rt.lastUsedAt DESC
            """)
    List<RefreshToken> findActiveByUserId(@Param("userId") Long userId, @Param("now") Instant now);

    long countByUserIdAndRevokedAtIsNullAndExpiresAtAfter(Long userId, Instant now);

    boolean existsByFamilyIdAndRevokedAtIsNullAndExpiresAtAfter(String familyId, Instant now);

    long countByRevokedAtIsNullAndExpiresAtAfter(Instant now);

    long countByRevokedAtIsNotNull();

    @Modifying
    @Query("""
            UPDATE RefreshToken rt
            SET rt.revokedAt = :now, rt.revokedReason = :reason
            WHERE rt.user.id = :userId AND rt.revokedAt IS NULL
            """)
    int revokeAllActiveByUserId(
            @Param("userId") Long userId,
            @Param("now") Instant now,
            @Param("reason") RevokeReason reason);

    @Modifying
    @Query("""
            UPDATE RefreshToken rt
            SET rt.revokedAt = :now, rt.revokedReason = :reason
            WHERE rt.familyId = :familyId AND rt.revokedAt IS NULL
            """)
    int revokeAllActiveByFamilyId(
            @Param("familyId") String familyId,
            @Param("now") Instant now,
            @Param("reason") RevokeReason reason);

    @Query(value = """
            SELECT rt FROM RefreshToken rt JOIN FETCH rt.user u
            WHERE (:keyword IS NULL OR :keyword = ''
                   OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:status IS NULL OR :status = '' OR :status = 'ALL'
                   OR (:status = 'ACTIVE' AND rt.revokedAt IS NULL AND rt.expiresAt > :now)
                   OR (:status = 'REVOKED' AND rt.revokedAt IS NOT NULL)
                   OR (:status = 'EXPIRED' AND rt.revokedAt IS NULL AND rt.expiresAt <= :now))
            """,
            countQuery = """
            SELECT COUNT(rt) FROM RefreshToken rt JOIN rt.user u
            WHERE (:keyword IS NULL OR :keyword = ''
                   OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:status IS NULL OR :status = '' OR :status = 'ALL'
                   OR (:status = 'ACTIVE' AND rt.revokedAt IS NULL AND rt.expiresAt > :now)
                   OR (:status = 'REVOKED' AND rt.revokedAt IS NOT NULL)
                   OR (:status = 'EXPIRED' AND rt.revokedAt IS NULL AND rt.expiresAt <= :now))
            """)
    Page<RefreshToken> searchAdminTokens(
            @Param("keyword") String keyword,
            @Param("status") String status,
            @Param("now") Instant now,
            Pageable pageable);

    @Modifying
    @Query("DELETE FROM RefreshToken rt WHERE rt.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
