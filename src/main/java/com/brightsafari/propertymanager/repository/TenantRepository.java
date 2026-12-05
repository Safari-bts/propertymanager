package com.brightsafari.propertymanager.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.brightsafari.propertymanager.domain.Tenant;

public interface TenantRepository extends JpaRepository<Tenant, Long> {

    List<Tenant> findAllByOrderByFullNameAsc();

    @Query("""
            select t from Tenant t
            where lower(t.fullName) like lower(concat('%', :q, '%'))
               or t.phone like concat('%', :q, '%')
               or lower(t.email) like lower(concat('%', :q, '%'))
            order by t.fullName""")
    List<Tenant> search(@Param("q") String q);
}
