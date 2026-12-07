package com.brightsafari.propertymanager.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.brightsafari.propertymanager.domain.EmailCode;

public interface EmailCodeRepository extends JpaRepository<EmailCode, Long> {

    /** The most recent code sent to this landlord. Older codes stop working once a new one is sent. */
    Optional<EmailCode> findFirstByLandlordIdOrderByIdDesc(Long landlordId);
}
