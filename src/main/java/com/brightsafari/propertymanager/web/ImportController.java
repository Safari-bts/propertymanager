package com.brightsafari.propertymanager.web;

import java.time.Duration;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.brightsafari.propertymanager.account.LandlordPrincipal;
import com.brightsafari.propertymanager.importer.ImportChecker;
import com.brightsafari.propertymanager.security.RateLimiter;
import com.brightsafari.propertymanager.importer.ImportDraft;
import com.brightsafari.propertymanager.importer.ImportRow;
import com.brightsafari.propertymanager.importer.ImportService;
import com.brightsafari.propertymanager.importer.TemplateWorkbook;

import jakarta.servlet.http.HttpSession;
import lombok.Data;

/**
 * Import page: download the template, upload a file, review every row, then save them all at once.
 * The rows being reviewed live in the session until they are imported or cancelled.
 */
@Controller
@RequestMapping("/import")
public class ImportController {

    static final String DRAFT = "importDraft";

    private final ImportService imports;

    private final RateLimiter limiter;

    public ImportController(ImportService imports, RateLimiter limiter) {
        this.imports = imports;
        this.limiter = limiter;
    }

    /** The review table posts every row back. */
    @Data
    public static class ImportForm {
        private List<ImportRow> rows = new ArrayList<>();
    }

    @InitBinder("form")
    void allowManyRows(WebDataBinder binder) {
        binder.setAutoGrowCollectionLimit(600);
    }

    @GetMapping
    public String start(Model model, HttpSession session) {
        model.addAttribute("claude", imports.claudeAvailable());
        model.addAttribute("hasDraft", session.getAttribute(DRAFT) != null);
        return "import/start";
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> template(@RequestParam(defaultValue = "en") String lang) {
        String language = "sw".equals(lang) ? "sw" : "en";
        String file = "sw".equals(language) ? "kiolezo-property-manager.xlsx" : "property-manager-template.xlsx";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file).build().toString())
                .body(TemplateWorkbook.build(language));
    }

    @PostMapping
    public String upload(@RequestParam(name = "file", required = false) MultipartFile file, HttpSession session,
                         @AuthenticationPrincipal LandlordPrincipal me, RedirectAttributes flash) {
        // Reading a file can cost a Claude request: at most 20 uploads an hour per landlord.
        if (!limiter.tryAcquire("import:" + me.id(), 20, Duration.ofHours(1))) {
            flash.addFlashAttribute("importError", "auth.tooMany");
            return "redirect:/import";
        }
        try {
            session.setAttribute(DRAFT, imports.read(file));
            return "redirect:/import/review";
        } catch (ImportService.ImportFileException e) {
            flash.addFlashAttribute("importError", e.messageKey());
            return "redirect:/import";
        }
    }

    @GetMapping("/review")
    public String review(Model model, HttpSession session) {
        ImportDraft draft = draft(session);
        if (draft == null) {
            return "redirect:/import";
        }
        return show(model, draft);
    }

    @PostMapping("/review")
    public String submit(@ModelAttribute("form") ImportForm form, @RequestParam(defaultValue = "check") String action,
                         Model model, HttpSession session, RedirectAttributes flash) {
        ImportDraft draft = draft(session);
        if (draft == null) {
            return "redirect:/import";
        }
        if ("cancel".equals(action)) {
            session.removeAttribute(DRAFT);
            flash.addFlashAttribute("toast", "import.cancelled");
            return "redirect:/import";
        }
        // Keep the landlord's edits (the form has exactly the rows of the draft, in order).
        if (form.getRows().size() == draft.getRows().size()) {
            draft.setRows(form.getRows());
            session.setAttribute(DRAFT, draft);
        }
        if ("import".equals(action)) {
            try {
                ImportService.Outcome outcome = imports.importRows(draft.getRows());
                session.removeAttribute(DRAFT);
                flash.addFlashAttribute("outcome", outcome);
                return "redirect:/import";
            } catch (ImportService.ImportFileException e) {
                model.addAttribute("importError", e.messageKey());
            } catch (RuntimeException e) {
                // e.g. someone else took a space between the check and the save: nothing was saved.
                model.addAttribute("importError", "import.err.saveFailed");
            }
        }
        return show(model, draft);
    }

    private String show(Model model, ImportDraft draft) {
        ImportChecker.Review review = imports.review(draft.getRows());
        model.addAttribute("draft", draft);
        model.addAttribute("review", review);
        return "import/review";
    }

    private static ImportDraft draft(HttpSession session) {
        return session.getAttribute(DRAFT) instanceof ImportDraft d ? d : null;
    }
}
