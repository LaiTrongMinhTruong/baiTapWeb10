package vn.iotstar.baitapweb10.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.iotstar.baitapweb10.entity.OtpCode;
import vn.iotstar.baitapweb10.entity.OtpPurpose;

import java.time.Instant;
import java.util.Optional;

public interface OtpCodeRepository extends JpaRepository<OtpCode, Long> {

    Optional<OtpCode> findTopByEmailIgnoreCaseAndPurposeOrderByCreatedAtDesc(String email, OtpPurpose purpose);

    Optional<OtpCode> findTopByEmailIgnoreCaseAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
            String email, OtpPurpose purpose);

    @Modifying
    @Query("UPDATE OtpCode o SET o.consumedAt = :now WHERE LOWER(o.email) = LOWER(:email) AND o.purpose = :purpose AND o.consumedAt IS NULL")
    int invalidateActiveOtps(@Param("email") String email, @Param("purpose") OtpPurpose purpose, @Param("now") Instant now);

    @Modifying
    @Query("DELETE FROM OtpCode o WHERE o.expiresAt < :cutoff")
    int deleteExpiredOtps(@Param("cutoff") Instant cutoff);
}
