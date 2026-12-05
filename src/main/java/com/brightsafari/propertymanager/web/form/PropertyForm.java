package com.brightsafari.propertymanager.web.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Data;

import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.domain.PropertyType;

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

    public static PropertyForm of(Property p) {
        PropertyForm f = new PropertyForm();
        f.setName(p.getName());
        f.setAddress(p.getAddress());
        f.setCity(p.getCity());
        f.setType(p.getType());
        return f;
    }
}
