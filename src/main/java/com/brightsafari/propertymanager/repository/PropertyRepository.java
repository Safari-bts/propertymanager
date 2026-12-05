package com.brightsafari.propertymanager.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.domain.PropertyType;

/** All queries are automatically limited to the signed-in landlord's rows (see LandlordOwnedEntity). */
public interface PropertyRepository extends JpaRepository<Property, Long> {

    record Summary(Long id, String name, String address, String city, PropertyType type, long units) {}

    @Query("""
            select new com.brightsafari.propertymanager.repository.PropertyRepository$Summary(
                   p.id, p.name, p.address, p.city, p.type, count(u.id))
            from Property p left join Unit u on u.property = p
            group by p.id, p.name, p.address, p.city, p.type
            order by p.name""")
    List<Summary> summaries();
}
