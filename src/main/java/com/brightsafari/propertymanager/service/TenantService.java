package com.brightsafari.propertymanager.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.brightsafari.propertymanager.account.CurrentLandlordResolver;
import com.brightsafari.propertymanager.domain.Tenant;
import com.brightsafari.propertymanager.repository.TenantRepository;
import com.brightsafari.propertymanager.web.form.TenantForm;

/** Renters, always for the signed-in landlord only. */
@Service
@Transactional
public class TenantService {

    private final TenantRepository tenants;
    private final CurrentLandlordResolver current;

    public TenantService(TenantRepository tenants, CurrentLandlordResolver current) {
        this.tenants = tenants;
        this.current = current;
    }

    @Transactional(readOnly = true)
    public List<Tenant> list(String query) {
        return query == null || query.isBlank() ? tenants.findAllByOrderByFullNameAsc() : tenants.search(query.trim());
    }

    @Transactional(readOnly = true)
    public Tenant get(Long id) {
        return Ownership.require(tenants.findById(id), current);
    }

    @Transactional(readOnly = true)
    public long count() {
        return tenants.count();
    }

    public Tenant create(TenantForm f) {
        return tenants.save(new Tenant(f.getFullName().trim(), normalisePhone(f.getPhone()),
                blankToNull(f.getEmail()), f.getPreferredLocale(), blankToNull(f.getNotes())));
    }

    public Tenant update(Long id, TenantForm f) {
        Tenant t = get(id);
        t.update(f.getFullName().trim(), normalisePhone(f.getPhone()),
                blankToNull(f.getEmail()), f.getPreferredLocale(), blankToNull(f.getNotes()));
        return t;
    }

    public void delete(Long id) {
        try {
            tenants.delete(get(id));
            tenants.flush();
        } catch (DataIntegrityViolationException e) {
            throw new PropertyService.InUseException();
        }
    }

    /** "+255 712 345 678" and "0712345678" are kept as typed, minus repeated spaces. */
    static String normalisePhone(String phone) {
        return phone.trim().replaceAll("\\s+", " ");
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
