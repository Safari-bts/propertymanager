package com.brightsafari.propertymanager.web.form;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

import lombok.Data;

import com.brightsafari.propertymanager.domain.PaymentMethod;

/** A new lease, optionally with the rent the tenant paid upfront when moving in. */
@Data
public class LeaseForm {

    @NotNull(message = "{v.required}")
    private Long unitId;

    @NotNull(message = "{v.required}")
    private Long tenantId;

    @NotNull(message = "{v.required}")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;

    /** Blank = the space's usual rent. */
    @DecimalMin(value = "1", message = "{v.positive}")
    @Digits(integer = 12, fraction = 2, message = "{v.amount}")
    private BigDecimal monthlyRent;

    @NotNull(message = "{v.required}")
    private Integer cycleMonths = 6;

    @DecimalMin(value = "0", message = "{v.positive}")
    @Digits(integer = 12, fraction = 2, message = "{v.amount}")
    private BigDecimal deposit;

    // ----- optional first payment -----

    @DecimalMin(value = "1", message = "{v.positive}")
    @Digits(integer = 12, fraction = 2, message = "{v.amount}")
    private BigDecimal upfrontAmount;

    private PaymentMethod upfrontMethod = PaymentMethod.MPESA;

    @Size(max = 60, message = "{v.tooLong}")
    private String upfrontReference;

    @AssertTrue(message = "{v.cycle}")
    public boolean isCycleValid() {
        return cycleMonths == null || cycleMonths == 1 || cycleMonths == 3 || cycleMonths == 6 || cycleMonths == 12;
    }

    @AssertTrue(message = "{v.endAfterStart}")
    public boolean isEndAfterStart() {
        return startDate == null || endDate == null || endDate.isAfter(startDate);
    }
}
