package com.brightsafari.propertymanager.web.form;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

import lombok.Data;

import com.brightsafari.propertymanager.domain.PaymentMethod;

@Data
public class PaymentForm {

    /** Used on the general "Record payment" page; the lease page sets it from the URL. */
    private Long leaseId;

    @NotNull(message = "{v.required}")
    @DecimalMin(value = "1", message = "{v.positive}")
    @Digits(integer = 12, fraction = 2, message = "{v.amount}")
    private BigDecimal amount;

    @NotNull(message = "{v.required}")
    @PastOrPresent(message = "{v.notFuture}")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate paidOn;

    @NotNull(message = "{v.required}")
    private PaymentMethod method = PaymentMethod.MPESA;

    @Size(max = 60, message = "{v.tooLong}")
    private String reference;

    @Size(max = 255, message = "{v.tooLong}")
    private String notes;
}
