package com.brightsafari.propertymanager.service;

import java.util.Optional;

import com.brightsafari.propertymanager.account.CurrentLandlordResolver;
import com.brightsafari.propertymanager.domain.LandlordOwnedEntity;

/**
 * Second line of defence after Hibernate's automatic landlord filter: anything loaded by id must belong
 * to the signed-in landlord, otherwise it is treated as not found.
 */
public final class Ownership {

    private Ownership() {}

    public static <T extends LandlordOwnedEntity> T require(Optional<T> found, CurrentLandlordResolver current) {
        Long me = current.resolveCurrentTenantIdentifier();
        return found.filter(e -> e.isOwnedBy(me)).orElseThrow(NotFoundException::new);
    }
}
