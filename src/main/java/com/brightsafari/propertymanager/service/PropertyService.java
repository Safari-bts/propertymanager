package com.brightsafari.propertymanager.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.account.CurrentLandlordResolver;
import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.domain.Unit;
import com.brightsafari.propertymanager.repository.PropertyRepository;
import com.brightsafari.propertymanager.repository.UnitRepository;
import com.brightsafari.propertymanager.web.form.PropertyForm;
import com.brightsafari.propertymanager.web.form.UnitForm;

/** Properties and the units inside them, always for the signed-in landlord only. */
@Service
@Transactional
public class PropertyService {

    private final PropertyRepository properties;
    private final UnitRepository units;
    private final CurrentLandlordResolver current;

    public PropertyService(PropertyRepository properties, UnitRepository units, CurrentLandlordResolver current) {
        this.properties = properties;
        this.units = units;
        this.current = current;
    }

    /** Thrown when a unit label is already used in the same property. */
    public static class DuplicateUnitException extends RuntimeException {}

    /** Thrown when something still depends on the record (e.g. a lease on one of its units). */
    public static class InUseException extends RuntimeException {}

    @Transactional(readOnly = true)
    public List<PropertyRepository.Summary> list() {
        return properties.summaries();
    }

    @Transactional(readOnly = true)
    public Property get(Long id) {
        return Ownership.require(properties.findById(id), current);
    }

    public Property create(PropertyForm f) {
        return properties.save(new Property(f.getName().trim(), f.getAddress().trim(), trim(f.getCity()), f.getType()));
    }

    public Property update(Long id, PropertyForm f) {
        Property p = get(id);
        p.update(f.getName().trim(), f.getAddress().trim(), trim(f.getCity()), f.getType());
        return p;
    }

    public void delete(Long id) {
        try {
            properties.delete(get(id));
            properties.flush();
        } catch (DataIntegrityViolationException e) {
            throw new InUseException();
        }
    }

    // ---------- Units ----------

    @Transactional(readOnly = true)
    public List<Unit> units(Long propertyId) {
        get(propertyId);
        return units.findByPropertyIdOrderByLabelAsc(propertyId);
    }

    @Transactional(readOnly = true)
    public Unit unit(Long propertyId, Long unitId) {
        Unit u = Ownership.require(units.findById(unitId), current);
        if (!u.getProperty().getId().equals(propertyId)) {
            throw new NotFoundException();
        }
        return u;
    }

    public Unit addUnit(Long propertyId, UnitForm f) {
        Property p = get(propertyId);
        String label = f.getLabel().trim();
        if (units.existsByPropertyIdAndLabelIgnoreCase(propertyId, label)) {
            throw new DuplicateUnitException();
        }
        return units.save(new Unit(p, label, f.getBedrooms(), f.getDefaultRent()));
    }

    public Unit updateUnit(Long propertyId, Long unitId, UnitForm f) {
        Unit u = unit(propertyId, unitId);
        String label = f.getLabel().trim();
        if (units.existsByPropertyIdAndLabelIgnoreCaseAndIdNot(propertyId, label, unitId)) {
            throw new DuplicateUnitException();
        }
        u.update(label, f.getBedrooms(), f.getDefaultRent());
        return u;
    }

    public void deleteUnit(Long propertyId, Long unitId) {
        try {
            units.delete(unit(propertyId, unitId));
            units.flush();
        } catch (DataIntegrityViolationException e) {
            throw new InUseException();
        }
    }

    @Transactional(readOnly = true)
    public long unitCount() {
        return units.count();
    }

    @Transactional(readOnly = true)
    public long propertyCount() {
        return properties.count();
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
