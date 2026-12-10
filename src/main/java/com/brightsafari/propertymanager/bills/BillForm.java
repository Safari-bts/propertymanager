package com.brightsafari.propertymanager.bills;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

import lombok.Data;

import com.brightsafari.propertymanager.web.form.Amounts;

@Data
public class BillForm {

    static final Set<Integer> REPEATS = Set.of(0, 1, 3, 6, 12);

    @NotNull(message = "{v.required}")
    private BillKind kind = BillKind.LAND_RENT;

    @NotBlank(message = "{v.required}")
    @Size(max = 120, message = "{v.tooLong}")
    private String title;

    /** Blank when the bill isn't for one property. */
    private Long propertyId;

    @NotNull(message = "{v.required}")
    @DecimalMin(value = "1", message = "{v.positive}")
    @Digits(integer = 12, fraction = 2, message = "{v.amount}")
    private BigDecimal amount;

    @NotNull(message = "{v.required}")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dueOn;

    @NotNull(message = "{v.required}")
    private Integer repeatMonths = 12;

    @AssertTrue(message = "{v.required}")
    public boolean isRepeatValid() {
        return repeatMonths == null || REPEATS.contains(repeatMonths);
    }

    static BillForm of(Bill b) {
        BillForm f = new BillForm();
        f.setKind(b.getKind());
        f.setTitle(b.getTitle());
        f.setPropertyId(b.getProperty() == null ? null : b.getProperty().getId());
        f.setAmount(Amounts.forInput(b.getAmount()));
        f.setDueOn(b.getNextDueOn());
        f.setRepeatMonths(b.getRepeatMonths());
        return f;
    }
}
