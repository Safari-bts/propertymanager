package com.brightsafari.propertymanager.web.form;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Data;

import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.domain.PropertyType;
import com.brightsafari.propertymanager.domain.Unit;

@Data
public class PropertyForm {

    @NotBlank(message = "{v.required}")
    @Size(max = 150, message = "{v.tooLong}")
    private String name;

    @NotBlank(message = "{v.required}")
    @Size(max = 255, message = "{v.tooLong}")
    private String address;

    @Size(max = 80, message = "{v.tooLong}")
    private String city;

    @NotNull(message = "{v.required}")
    private PropertyType type = PropertyType.APARTMENT;

    /** Whole house only: its monthly rent. */
    @DecimalMin(value = "0", message = "{v.positive}")
    @Digits(integer = 12, fraction = 2, message = "{v.amount}")
    private BigDecimal houseRent;

    /** Whole house only. */
    @Min(value = 1, message = "{v.range}")
    @Max(value = 20, message = "{v.range}")
    private Integer houseBedrooms;

    public static PropertyForm of(Property p, Unit whole) {
        PropertyForm f = new PropertyForm();
        f.setName(p.getName());
        f.setAddress(p.getAddress());
        f.setCity(p.getCity());
        f.setType(p.getType());
        if (whole != null) {
            f.setHouseRent(Amounts.forInput(whole.getDefaultRent()));
            f.setHouseBedrooms(whole.getBedrooms());
        }
        return f;
    }
}
