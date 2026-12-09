package com.brightsafari.propertymanager.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.brightsafari.propertymanager.domain.EmailCode;

public interface EmailCodeRepository extends JpaRepository<EmailCode, Long> {

    /** The most recent code of this kind sent to this landlord. Older codes stop working once a new one is sent. */
    Optional<EmailCode> findFirstByLandlordIdAndPurposeOrderByIdDesc(Long landlordId, String purpose);

    /** How many codes of this kind were sent since a moment (caps password-reset emails per day). */
    long countByLandlordIdAndPurposeAndCreatedAtAfter(Long landlordId, String purpose, Instant since);
}
