package com.brightsafari.propertymanager.dto;

import com.brightsafari.propertymanager.domain.Property;

public record PropertyDto(
    Long id,
    String name,
    String address,
    String badgeStyle, // Java will build the full CSS string
    String formattedType
) {
    public static PropertyDto from(Property property) {
        boolean isCommercial = "COMMERCIAL".equals(property.getPropertyType());
        
        String bgColor = isCommercial ? "rgba(217, 119, 6, 0.1)" : "rgba(15, 118, 110, 0.1)";
        String textColor = isCommercial ? "#D97706" : "#0F766E";
        
        // Build the complete CSS string safely in Java
        String style = String.format(
            "background-color: %s; color: %s; padding: 0.25rem 0.75rem; border-radius: 9999px; font-size: 0.8rem; font-weight: 600;",
            bgColor, textColor
        );
            
        String formatted = property.getPropertyType().charAt(0) 
            + property.getPropertyType().substring(1).toLowerCase();

        return new PropertyDto(
            property.getId(),
            property.getName(),
            property.getAddress(),
            style,
            formatted
        );
    }
}