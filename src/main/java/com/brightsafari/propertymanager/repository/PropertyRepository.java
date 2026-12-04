package com.brightsafari.propertymanager.repository;

import com.brightsafari.propertymanager.domain.Property;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PropertyRepository extends JpaRepository<Property, Long> {
    // We don't need to write any queries! The Hibernate Filter will 
    // automatically append WHERE landlord_id = ? to findAll()
}