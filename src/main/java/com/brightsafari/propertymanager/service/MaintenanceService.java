package com.brightsafari.propertymanager.service;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.account.CurrentLandlordResolver;
import com.brightsafari.propertymanager.domain.MaintenancePriority;
import com.brightsafari.propertymanager.domain.MaintenanceRequest;
import com.brightsafari.propertymanager.domain.MaintenanceStatus;
import com.brightsafari.propertymanager.domain.Tenant;
import com.brightsafari.propertymanager.domain.Unit;
import com.brightsafari.propertymanager.repository.MaintenanceRepository;
import com.brightsafari.propertymanager.repository.TenantRepository;
import com.brightsafari.propertymanager.repository.UnitRepository;
import com.brightsafari.propertymanager.web.form.MaintenanceForm;

/** Repair requests per space, for the signed-in landlord only. */
@Service
@Transactional
public class MaintenanceService {

    /** Open first, then most urgent, then newest. */
    static final Comparator<MaintenanceRequest> ORDER = Comparator
            .comparing((MaintenanceRequest m) -> m.getStatus() == MaintenanceStatus.RESOLVED)
            .thenComparing(m -> -m.getPriority().ordinal())
            .thenComparing(MaintenanceRequest::getReportedOn, Comparator.reverseOrder());

    private final MaintenanceRepository requests;
    private final UnitRepository units;
    private final TenantRepository tenants;
    private final CurrentLandlordResolver current;

    public MaintenanceService(MaintenanceRepository requests, UnitRepository units, TenantRepository tenants,
                              CurrentLandlordResolver current) {
        this.requests = requests;
        this.units = units;
        this.tenants = tenants;
        this.current = current;
    }

    /** All requests, optionally only those with one status. */
    @Transactional(readOnly = true)
    public List<MaintenanceRequest> list(MaintenanceStatus status) {
        return requests.findAllWithDetails().stream()
                .filter(m -> status == null || m.getStatus() == status)
                .sorted(ORDER)
                .toList();
    }

    @Transactional(readOnly = true)
    public MaintenanceRequest get(Long id) {
        return Ownership.require(requests.findWithDetails(id), current);
    }

    public MaintenanceRequest create(MaintenanceForm f) {
        Unit unit = Ownership.require(units.findById(f.getUnitId()), current);
        MaintenanceRequest m = new MaintenanceRequest(unit);
        apply(m, unit, f);
        return requests.save(m);
    }

    public MaintenanceRequest update(Long id, MaintenanceForm f) {
        MaintenanceRequest m = get(id);
        Unit unit = Ownership.require(units.findById(f.getUnitId()), current);
        apply(m, unit, f);
        return m;
    }

    private void apply(MaintenanceRequest m, Unit unit, MaintenanceForm f) {
        Tenant tenant = f.getTenantId() == null ? null : Ownership.require(tenants.findById(f.getTenantId()), current);
        m.update(unit, tenant, f.getTitle().trim(), blankToNull(f.getDescription()), f.getCategory(), f.getPriority(),
                f.getStatus(), f.getReportedOn(), f.getResolvedOn(), f.getCost());
    }

    public void delete(Long id) {
        requests.delete(get(id));
    }

    /** Counts for the dashboard: open requests and how many of them are urgent. */
    @Transactional(readOnly = true)
    public long[] openAndUrgent() {
        List<MaintenanceRequest> open = list(null).stream().filter(MaintenanceRequest::isOpen).toList();
        long urgent = open.stream().filter(m -> m.getPriority() == MaintenancePriority.URGENT
                || m.getPriority() == MaintenancePriority.HIGH).count();
        return new long[] {open.size(), urgent};
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
