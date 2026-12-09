package com.brightsafari.propertymanager.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.brightsafari.propertymanager.admin.AppSettings;

/** Reading uploads, before anything touches the database. */
class ImportServiceReadTest {

    final AppSettings settings = mock(AppSettings.class);
    PortfolioReader.Input sent;
    final PortfolioReader fake = input -> {
        sent = input;
        return new ExtractedPortfolio(java.util.List.of(new ExtractedPortfolio.Space("Mwenge Plaza", "COMMERCIAL",
                "Mwenge", "Dar es Salaam", "F1", "FRAME", "300000", "Asha Test", "0700000501", "", "", "2026-07-01",
                "6", "2026-12-31", "", "", "MPESA", "")), "Frame 4 was crossed out, so it was skipped.");
    };
    final ImportService service = new ImportService(fake, settings, null, null, null, null, null, null, null);

    static MockMultipartFile file(String name, String content) {
        return new MockMultipartFile("file", name, "application/octet-stream", content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theTemplateNeedsNoClaude() {
        when(settings.aiEnabled()).thenReturn(false);
        ImportDraft d = service.read(file("data.csv", "Property,Room,Tenant,Phone\nBlock C,C1,Asha Test,0700000502\n"));
        assertThat(d.getSource()).isEqualTo(ImportDraft.Source.TEMPLATE);
        assertThat(d.getRows()).hasSize(1);
        assertThat(sent).isNull();
    }

    @Test
    void otherFilesGoToClaudeWhenItIsOn() {
        when(settings.aiEnabled()).thenReturn(true);
        ImportDraft d = service.read(file("records.pdf", "%PDF-1.4"));
        assertThat(d.getSource()).isEqualTo(ImportDraft.Source.CLAUDE);
        assertThat(d.getNote()).contains("crossed out");
        assertThat(d.getRows().get(0).getSpaceType()).isEqualTo("FRAME");
        assertThat(sent.kind()).isEqualTo(ImportFiles.Kind.PDF);
    }

    @Test
    void refusesWhatItCannotRead() {
        when(settings.aiEnabled()).thenReturn(false);
        assertThatThrownBy(() -> service.read(file("records.pdf", "%PDF-1.4")))
                .hasMessage("import.err.aiOff");
        assertThatThrownBy(() -> service.read(file("notes.csv", "just some notes\nnothing more\n")))
                .hasMessage("import.err.notTemplate");
        assertThatThrownBy(() -> service.read(file("virus.exe", "MZ")))
                .hasMessage("import.err.type");
        assertThatThrownBy(() -> service.read(file("empty.csv", "")))
                .hasMessage("import.err.empty");
        assertThatThrownBy(() -> service.read(file("broken.xlsx", "not really excel")))
                .hasMessage("import.err.unreadable");
    }
}
