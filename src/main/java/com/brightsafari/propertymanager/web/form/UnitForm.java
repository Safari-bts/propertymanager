package com.brightsafari.propertymanager.web.form;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import lombok.Data;

import com.brightsafari.propertymanager.domain.Unit;

@Data
public class UnitForm {

    @NotBlank(message = "{v.required}")
    @Size(max = 40, message = "{v.tooLong}")
    private String label;

    @Min(value = 0, message = "{v.range}")
    @Max(value = 20, message = "{v.range}")
    private Integer bedrooms;

    @DecimalMin(value = "0", message = "{v.positive}")
    @Digits(integer = 12, fraction = 2, message = "{v.amount}")
    private BigDecimal defaultRent;

    public static UnitForm of(Unit u) {
        UnitForm f = new UnitForm();
        f.setLabel(u.getLabel());
        f.setBedrooms(u.getBedrooms());
        f.setDefaultRent(u.getDefaultRent());
        return f;
    }
}
