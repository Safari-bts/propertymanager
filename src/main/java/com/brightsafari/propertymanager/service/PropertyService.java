package com.brightsafari.propertymanager.service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.account.CurrentLandlordResolver;
import com.brightsafari.propertymanager.domain.Lease;
import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.domain.PropertyType;
import com.brightsafari.propertymanager.domain.SpaceKind;
import com.brightsafari.propertymanager.domain.Unit;
import com.brightsafari.propertymanager.repository.LeaseRepository;
import com.brightsafari.propertymanager.repository.PropertyRepository;
import com.brightsafari.propertymanager.repository.UnitRepository;
import com.brightsafari.propertymanager.web.form.PropertyForm;
import com.brightsafari.propertymanager.web.form.UnitForm;

/**
 * Properties and their spaces, always for the signed-in landlord only.
 * Apartments hold rooms, commercial properties hold frames, mixed-use holds either,
 * and a whole house has exactly one hidden space that carries its rent.
 */
@Service
@Transactional
public class PropertyService {

    private final PropertyRepository properties;
    private final UnitRepository units;
    private final LeaseRepository leases;
    private final CurrentLandlordResolver current;

    public PropertyService(PropertyRepository properties, UnitRepository units, LeaseRepository leases,
                           CurrentLandlordResolver current) {
        this.properties = properties;
        this.units = units;
        this.leases = leases;
        this.current = current;
    }

    /** Thrown when a space label is already used in the same property. */
    public static class DuplicateUnitException extends RuntimeException {}

    /** Thrown when something still depends on the record (e.g. a lease on one of its spaces). */
    public static class InUseException extends RuntimeException {}

    /** Thrown when the new property type does not fit the spaces it already has. */
    public static class TypeChangeException extends RuntimeException {}

    /** A space and, if let, who is renting it. */
    public record SpaceRow(Unit unit, Lease lease) {}

    @Transactional(readOnly = true)
    public List<PropertyRepository.Summary> list() {
        return properties.summaries();
    }

    @Transactional(readOnly = true)
    public Property get(Long id) {
        return Ownership.require(properties.findById(id), current);
    }

    public Property create(PropertyForm f) {
        Property p = properties.save(new Property(f.getName().trim(), f.getAddress().trim(), trim(f.getCity()), f.getType()));
        if (p.getType().isWhole()) {
            saveWhole(p, null, f);
        }
        return p;
    }

    public Property update(Long id, PropertyForm f) {
        Property p = get(id);
        PropertyType from = p.getType(), to = f.getType();
        List<Unit> existing = units.findByPropertyId(id);
        Unit whole = existing.stream().filter(Unit::isWhole).findFirst().orElse(null);

        if (from != to) {
            boolean spacesFit = existing.stream().filter(u -> !u.isWhole()).allMatch(u -> to.kinds().contains(u.getKind()));
            if (!spacesFit) {
                throw new TypeChangeException();
            }
            if (whole != null && !to.isWhole()) {
                if (leases.existsByUnitId(whole.getId())) {
                    throw new TypeChangeException();
                }
                units.delete(whole);
                whole = null;
            }
        }
        p.update(f.getName().trim(), f.getAddress().trim(), trim(f.getCity()), to);
        if (to.isWhole()) {
            saveWhole(p, whole, f);
        }
        return p;
    }

    private void saveWhole(Property p, Unit whole, PropertyForm f) {
        Unit u = whole != null ? whole : new Unit(p, Unit.WHOLE_LABEL, SpaceKind.WHOLE);
        u.update(Unit.WHOLE_LABEL, SpaceKind.WHOLE, null, f.getHouseBedrooms(), null, f.getHouseRent());
        units.save(u);
    }

    public void delete(Long id) {
        try {
            properties.delete(get(id));
            properties.flush();
        } catch (DataIntegrityViolationException e) {
            throw new InUseException();
        }
    }

    // ---------- Spaces (rooms / frames / whole house) ----------

    @Transactional(readOnly = true)
    public List<Unit> units(Long propertyId) {
        get(propertyId);
        return units.findByPropertyIdOrderByLabelAsc(propertyId);
    }

    /** Spaces of a property with their current tenant, if any. */
    @Transactional(readOnly = true)
    public List<SpaceRow> spaces(Long propertyId) {
        List<Unit> list = units(propertyId);
        Map<Long, Lease> byUnit = leases.findActiveByProperty(propertyId).stream()
                .collect(Collectors.toMap(l -> l.getUnit().getId(), Function.identity(), (a, b) -> a));
        return list.stream().map(u -> new SpaceRow(u, byUnit.get(u.getId()))).toList();
    }

    /** The hidden space of a whole house, or null. */
    @Transactional(readOnly = true)
    public Unit wholeSpace(Long propertyId) {
        return units(propertyId).stream().filter(Unit::isWhole).findFirst().orElse(null);
    }

    @Transactional(readOnly = true)
    public Unit unit(Long propertyId, Long unitId) {
        Unit u = Ownership.require(units.findById(unitId), current);
        if (!u.getProperty().getId().equals(propertyId) || u.isWhole()) {
            throw new NotFoundException();
        }
        return u;
    }

    public Unit addUnit(Long propertyId, UnitForm f) {
        Property p = get(propertyId);
        SpaceKind kind = kindFor(p, f.getKind());
        String label = f.getLabel().trim();
        if (units.existsByPropertyIdAndLabelIgnoreCase(propertyId, label)) {
            throw new DuplicateUnitException();
        }
        Unit u = new Unit(p, label, kind);
        u.update(label, kind, f.getRoomType(), f.getBedrooms(), f.getSizeSqm(), f.getDefaultRent());
        return units.save(u);
    }

    public Unit updateUnit(Long propertyId, Long unitId, UnitForm f) {
        Unit u = unit(propertyId, unitId);
        SpaceKind kind = kindFor(u.getProperty(), f.getKind());
        String label = f.getLabel().trim();
        if (units.existsByPropertyIdAndLabelIgnoreCaseAndIdNot(propertyId, label, unitId)) {
            throw new DuplicateUnitException();
        }
        u.update(label, kind, f.getRoomType(), f.getBedrooms(), f.getSizeSqm(), f.getDefaultRent());
        return u;
    }

    /** Single-kind properties decide the kind; mixed-use takes the choice if it is allowed. */
    static SpaceKind kindFor(Property p, SpaceKind requested) {
        List<SpaceKind> allowed = p.getType().kinds();
        if (p.getType().isWhole()) {
            throw new NotFoundException(); // a whole house has no rooms or frames to add
        }
        return requested != null && allowed.contains(requested) ? requested : allowed.get(0);
    }

    public void deleteUnit(Long propertyId, Long unitId) {
        try {
            units.delete(unit(propertyId, unitId));
            units.flush();
        } catch (DataIntegrityViolationException e) {
            throw new InUseException();
        }
    }

    /** Spaces the landlord can let: rooms, frames and whole houses. */
    @Transactional(readOnly = true)
    public List<Unit> allSpaces() {
        return units.findAllWithProperty();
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
