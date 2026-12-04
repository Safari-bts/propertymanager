package com.brightsafari.propertymanager.web;

import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.repository.PropertyRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/test")
public class TestApiController {

    private final PropertyRepository propertyRepository;

    public TestApiController(PropertyRepository propertyRepository) {
        this.propertyRepository = propertyRepository;
    }

    @GetMapping("/properties")
    public List<Property> getMyProperties() {
        // Notice there is NO filtering logic here. 
        // Hibernate handles it automatically behind the scenes!
        return propertyRepository.findAll();
    }
}