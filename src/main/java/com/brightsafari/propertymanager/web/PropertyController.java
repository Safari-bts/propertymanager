package com.brightsafari.propertymanager.web;

import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.repository.PropertyRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/properties")
public class PropertyController {

    private final PropertyRepository propertyRepository;

    public PropertyController(PropertyRepository propertyRepository) {
        this.propertyRepository = propertyRepository;
    }

    // 1. List all properties (Good to have if user clicks "Properties" in navbar)
    @GetMapping
    public String listProperties(Model model) {
        model.addAttribute("properties", propertyRepository.findAll());
        return "dashboard"; // Re-using dashboard as the list view for now
    }

    // 2. Show Form to Add New Property
    @GetMapping("/new")
    public String showCreateForm(Model model) {
        model.addAttribute("property", new Property());
        return "properties/form";
    }

    // 3. Show Form to Edit Existing Property
    @GetMapping("/{id}/edit")
    public String showEditForm(@PathVariable Long id, Model model) {
        Property property = propertyRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid property Id:" + id));
        model.addAttribute("property", property);
        return "properties/form";
    }

    // 4. Save Property
    @PostMapping("/save")
    public String saveProperty(@ModelAttribute("property") Property property) {
        propertyRepository.save(property);
        return "redirect:/dashboard";
    }

    // 5. Delete Property
    @PostMapping("/{id}/delete")
    public String deleteProperty(@PathVariable Long id) {
        propertyRepository.deleteById(id);
        return "redirect:/dashboard";
    }
}