package com.brightsafari.propertymanager.support;

import java.util.List;
import java.util.Locale;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** JSON endpoints for the support chat bubble. Public: it only ever returns FAQ text. */
@RestController
@RequestMapping("/api/support")
public class SupportChatController {

    private final SupportChatService service;

    public SupportChatController(SupportChatService service) {
        this.service = service;
    }

    /** A message is either free text or a clicked FAQ chip. */
    public record ChatRequest(@Size(max = 500) String message, Integer faqId) {}

    @GetMapping("/starters")
    public List<SupportChatService.Suggestion> starters(Locale locale) {
        return service.starters(locale);
    }

    @PostMapping("/chat")
    public SupportChatService.Reply chat(@Valid @RequestBody ChatRequest request, Locale locale) {
        if (request.faqId() != null) {
            return service.answer(request.faqId(), locale);
        }
        return service.ask(request.message(), locale);
    }
}
