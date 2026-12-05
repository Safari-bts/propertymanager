package com.brightsafari.propertymanager.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.brightsafari.propertymanager.domain.Landlord;

public interface LandlordRepository extends JpaRepository<Landlord, Long> {

    Optional<Landlord> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);
}
