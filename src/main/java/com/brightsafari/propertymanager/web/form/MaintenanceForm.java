package com.brightsafari.propertymanager.web.form;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

import lombok.Data;

import com.brightsafari.propertymanager.domain.MaintenanceCategory;
import com.brightsafari.propertymanager.domain.MaintenancePriority;
import com.brightsafari.propertymanager.domain.MaintenanceRequest;
import com.brightsafari.propertymanager.domain.MaintenanceStatus;

@Data
public class MaintenanceForm {

    @NotNull(message = "{v.required}")
    private Long unitId;

    /** Who reported it; blank when the landlord spotted it. */
    private Long tenantId;

    @NotBlank(message = "{v.required}")
    @Size(max = 150, message = "{v.tooLong}")
    private String title;

    @Size(max = 1000, message = "{v.tooLong}")
    private String description;

    @NotNull(message = "{v.required}")
    private MaintenanceCategory category = MaintenanceCategory.PLUMBING;

    @NotNull(message = "{v.required}")
    private MaintenancePriority priority = MaintenancePriority.MEDIUM;

    @NotNull(message = "{v.required}")
    private MaintenanceStatus status = MaintenanceStatus.OPEN;

    @NotNull(message = "{v.required}")
    @PastOrPresent(message = "{v.notFuture}")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate reportedOn;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate resolvedOn;

    @DecimalMin(value = "0", message = "{v.positive}")
    @Digits(integer = 12, fraction = 2, message = "{v.amount}")
    private BigDecimal cost;

    public static MaintenanceForm of(MaintenanceRequest m) {
        MaintenanceForm f = new MaintenanceForm();
        f.setUnitId(m.getUnit().getId());
        f.setTenantId(m.getTenant() != null ? m.getTenant().getId() : null);
        f.setTitle(m.getTitle());
        f.setDescription(m.getDescription());
        f.setCategory(m.getCategory());
        f.setPriority(m.getPriority());
        f.setStatus(m.getStatus());
        f.setReportedOn(m.getReportedOn());
        f.setResolvedOn(m.getResolvedOn());
        f.setCost(Amounts.forInput(m.getCost()));
        return f;
    }
}
