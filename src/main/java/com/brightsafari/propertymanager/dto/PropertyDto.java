package com.brightsafari.propertymanager.dto;

import com.brightsafari.propertymanager.domain.Property;

public record PropertyDto(
    Long id,
    String name,
    String address,
    String typeBadgeColor, // Logic moved to Java!
    String formattedType
) {
    // Static factory method to map Entity to DTO
    public static PropertyDto from(Property property) {
        String badgeColor = "COMMERCIAL".equals(property.getPropertyType()) 
            ? "rgba(217, 119, 6, 0.1); color: #D97706;" // Amber for commercial
            : "rgba(15, 118, 110, 0.1); color: #0F766E;"; // Teal for residential
            
        String formatted = property.getPropertyType().charAt(0) 
            + property.getPropertyType().substring(1).toLowerCase();

        return new PropertyDto(
            property.getId(),
            property.getName(),
            property.getAddress(),
            badgeColor,
            formatted
        );
    }
}