package com.brightsafari.propertymanager.repository;

import com.brightsafari.propertymanager.domain.Landlord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LandlordRepository extends JpaRepository<Landlord, Long> {
    
    // Spring Data JPA automatically writes the SQL for this!
    Optional<Landlord> findByEmail(String email);
    
}