package com.brightsafari.propertymanager.web.form;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import lombok.Data;

import com.brightsafari.propertymanager.domain.RoomType;
import com.brightsafari.propertymanager.domain.SpaceKind;
import com.brightsafari.propertymanager.domain.Unit;

/** A room or a frame. Only the fields that fit its kind are kept. */
@Data
public class UnitForm {

    @NotBlank(message = "{v.required}")
    @Size(max = 40, message = "{v.tooLong}")
    private String label;

    /** Chosen only in mixed-use properties; otherwise set from the property type. */
    private SpaceKind kind;

    private RoomType roomType = RoomType.SINGLE;

    @Min(value = 1, message = "{v.range}")
    @Max(value = 20, message = "{v.range}")
    private Integer bedrooms;

    @DecimalMin(value = "1", message = "{v.positive}")
    @Digits(integer = 5, fraction = 1, message = "{v.amount}")
    private BigDecimal sizeSqm;

    @DecimalMin(value = "0", message = "{v.positive}")
    @Digits(integer = 12, fraction = 2, message = "{v.amount}")
    private BigDecimal defaultRent;

    public static UnitForm of(Unit u) {
        UnitForm f = new UnitForm();
        f.setLabel(u.getLabel());
        f.setKind(u.getKind());
        f.setRoomType(u.getRoomType() != null ? u.getRoomType() : RoomType.SINGLE);
        f.setBedrooms(u.getBedrooms());
        f.setSizeSqm(Amounts.forInput(u.getSizeSqm()));
        f.setDefaultRent(Amounts.forInput(u.getDefaultRent()));
        return f;
    }
}
