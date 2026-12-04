package com.brightsafari.propertymanager.tenant;

import org.hibernate.context.spi.CurrentTenantIdentifierResolver;

public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<Long> {

    @Override
    public Long resolveCurrentTenantIdentifier() {
        Long tenantId = TenantContext.getTenantId();
        // Hibernate doesn't like null tenant IDs. If there's no user, return a dummy ID (e.g., -1) 
        // which will match no records.
        return tenantId != null ? tenantId : -1L; 
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }
}