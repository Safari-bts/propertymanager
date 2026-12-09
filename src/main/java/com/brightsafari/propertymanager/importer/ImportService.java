package com.brightsafari.propertymanager.importer;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.brightsafari.propertymanager.admin.AppSettings;
import com.brightsafari.propertymanager.domain.Lease;
import com.brightsafari.propertymanager.domain.Property;
import com.brightsafari.propertymanager.domain.PropertyType;
import com.brightsafari.propertymanager.domain.SpaceKind;
import com.brightsafari.propertymanager.domain.Tenant;
import com.brightsafari.propertymanager.domain.Unit;
import com.brightsafari.propertymanager.repository.LeaseRepository;
import com.brightsafari.propertymanager.repository.PropertyRepository;
import com.brightsafari.propertymanager.repository.TenantRepository;
import com.brightsafari.propertymanager.repository.UnitRepository;
import com.brightsafari.propertymanager.service.LeaseService;
import com.brightsafari.propertymanager.service.PropertyService;
import com.brightsafari.propertymanager.service.TenantService;
import com.brightsafari.propertymanager.web.form.LeaseForm;
import com.brightsafari.propertymanager.web.form.PaymentForm;
import com.brightsafari.propertymanager.web.form.PropertyForm;
import com.brightsafari.propertymanager.web.form.TenantForm;
import com.brightsafari.propertymanager.web.form.UnitForm;

/**
 * Bulk import of a landlord's existing records: read a file into rows, check them, and save them all at once.
 *
 * <ol>
 *   <li>Our spreadsheet template (or a sheet laid out like it) is read directly, without AI.</li>
 *   <li>Anything else (PDF, Word, a photo, a free-form spreadsheet) is read by Claude, if Claude is switched on.</li>
 *   <li>Nothing is saved until the landlord has reviewed every row; then everything is saved in one transaction,
 *       through the same services as the normal forms, so imported data follows the same rules.</li>
 * </ol>
 */
@Service
public class ImportService {

    private static final Logger log = LoggerFactory.getLogger(ImportService.class);

    public static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    /** Claude's limit for one image. */
    static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
    static final int MAX_ROWS = 500;

    /** A problem with the upload itself, explained to the landlord by its message key. */
    public static class ImportFileException extends RuntimeException {
        private final String messageKey;

        public ImportFileException(String messageKey) {
            super(messageKey);
            this.messageKey = messageKey;
        }

        public String messageKey() {
            return messageKey;
        }
    }

    /** What an import created. */
    public record Outcome(int properties, int spaces, int tenants, int leases, int payments) implements java.io.Serializable {}

    private final PortfolioReader reader;
    private final AppSettings settings;
    private final PropertyService propertyService;
    private final TenantService tenantService;
    private final LeaseService leaseService;
    private final PropertyRepository properties;
    private final UnitRepository units;
    private final TenantRepository tenants;
    private final LeaseRepository leases;

    public ImportService(PortfolioReader reader, AppSettings settings, PropertyService propertyService,
                         TenantService tenantService, LeaseService leaseService, PropertyRepository properties,
                         UnitRepository units, TenantRepository tenants, LeaseRepository leases) {
        this.reader = reader;
        this.settings = settings;
        this.propertyService = propertyService;
        this.tenantService = tenantService;
        this.leaseService = leaseService;
        this.properties = properties;
        this.units = units;
        this.tenants = tenants;
        this.leases = leases;
    }

    public boolean claudeAvailable() {
        return settings.aiEnabled();
    }

    // ------------------------------------------------------------------ 1. read

    public ImportDraft read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ImportFileException("import.err.empty");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new ImportFileException("import.err.tooBig");
        }
        String name = Optional.ofNullable(file.getOriginalFilename()).map(n -> n.replaceAll("^.*[\\\\/]", "")).orElse("file");
        ImportFiles.Kind kind = ImportFiles.Kind.of(name);
        if (kind == null) {
            throw new ImportFileException("import.err.type");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ImportFileException("import.err.unreadable");
        }

        ImportDraft draft = new ImportDraft();
        draft.setFileName(name);
        try {
            List<ImportFiles.Table> tables = switch (kind) {
                case SPREADSHEET -> ImportFiles.spreadsheet(bytes);
                case CSV -> List.of(ImportFiles.csv(bytes));
                default -> null;
            };
            Optional<List<ImportRow>> template = tables == null ? Optional.empty() : TemplateParser.parse(tables);
            if (template.isPresent()) {
                draft.setSource(ImportDraft.Source.TEMPLATE);
                draft.setRows(template.get());
            } else {
                draft.setSource(ImportDraft.Source.CLAUDE);
                readWithClaude(draft, kind, name, bytes, tables);
            }
        } catch (ImportFiles.UnreadableFileException e) {
            log.info("Import file could not be opened: {}", e.getCause() == null ? e : e.getCause().getClass().getSimpleName());
            throw new ImportFileException("import.err.unreadable");
        }

        List<ImportRow> rows = new ArrayList<>(draft.getRows().stream().filter(r -> !r.isEmpty()).toList());
        if (rows.isEmpty()) {
            throw new ImportFileException("import.err.noRows");
        }
        if (rows.size() > MAX_ROWS) {
            throw new ImportFileException("import.err.tooManyRows");
        }
        ImportChecker.fillDefaults(rows);
        draft.setRows(rows);
        return draft;
    }

    private void readWithClaude(ImportDraft draft, ImportFiles.Kind kind, String name, byte[] bytes,
                                List<ImportFiles.Table> tables) {
        if (!settings.aiEnabled()) {
            throw new ImportFileException(tables != null ? "import.err.notTemplate" : "import.err.aiOff");
        }
        PortfolioReader.Input input = switch (kind) {
            case PDF -> PortfolioReader.Input.ofFile(kind, name, bytes, "application/pdf");
            case IMAGE -> {
                if (bytes.length > MAX_IMAGE_BYTES) {
                    throw new ImportFileException("import.err.imageTooBig");
                }
                yield PortfolioReader.Input.ofFile(kind, name, bytes, imageType(name));
            }
            case WORD -> PortfolioReader.Input.ofText(kind, name, ImportFiles.word(bytes));
            case TEXT -> PortfolioReader.Input.ofText(kind, name, ImportFiles.plainText(bytes));
            case SPREADSHEET, CSV -> PortfolioReader.Input.ofText(kind, name, ImportFiles.asText(tables));
        };
        if (input.text() != null && input.text().isBlank()) {
            throw new ImportFileException("import.err.noRows");
        }
        ExtractedPortfolio result;
        try {
            result = reader.read(input);
        } catch (PortfolioReader.ReadUnavailableException e) {
            throw new ImportFileException(e.messageKey());
        }
        draft.setNote(result.note() == null ? "" : result.note().strip());
        draft.setRows(result.spaces() == null ? List.of()
                : new ArrayList<>(result.spaces().stream().map(ExtractedPortfolio.Space::toRow).toList()));
    }

    private static String imageType(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".png") ? "image/png" : n.endsWith(".webp") ? "image/webp" : "image/jpeg";
    }

    // ------------------------------------------------------------------ 2. check

    @Transactional(readOnly = true)
    public ImportChecker.Review review(List<ImportRow> rows) {
        return ImportChecker.check(rows, existing(), leaseService.today());
    }

    /** The landlord's current properties, spaces and tenants (only theirs: queries are limited to them). */
    private ImportChecker.Existing existing() {
        Map<String, PropertyType> props = new HashMap<>();
        for (Property p : properties.findAll()) {
            props.putIfAbsent(Values.nameKey(p.getName()), p.getType());
        }
        Set<Long> occupied = new HashSet<>(leases.activeUnitIds());
        Map<String, ImportChecker.ExistingSpace> spaces = new HashMap<>();
        for (Unit u : units.findAllWithProperty()) {
            spaces.put(spaceKey(u), new ImportChecker.ExistingSpace(u.getKind(), occupied.contains(u.getId()), u.getDefaultRent()));
        }
        Map<String, String> byPhone = new HashMap<>();
        for (Tenant t : tenants.findAll()) {
            byPhone.putIfAbsent(Values.phoneKey(t.getPhone()), t.getFullName());
        }
        return new ImportChecker.Existing(props, spaces, byPhone);
    }

    private static String spaceKey(Unit u) {
        return Values.nameKey(u.getProperty().getName()) + "|" + (u.isWhole() ? "" : u.getLabel().toLowerCase(Locale.ROOT));
    }

    // ------------------------------------------------------------------ 3. save

    /** Saves every included row, or nothing: one transaction. Re-checks first, against the data as it is now. */
    @Transactional
    public Outcome importRows(List<ImportRow> rows) {
        ImportChecker.Review review = review(rows);
        if (!review.ready()) {
            throw new ImportFileException("import.err.notReady");
        }
        Map<String, Property> propertyByKey = new HashMap<>();
        for (Property p : properties.findAll()) {
            propertyByKey.putIfAbsent(Values.nameKey(p.getName()), p);
        }
        Map<String, Unit> unitByKey = new HashMap<>();
        for (Unit u : units.findAllWithProperty()) {
            unitByKey.put(spaceKey(u), u);
        }
        Map<String, Tenant> tenantByPhone = new HashMap<>();
        for (Tenant t : tenants.findAll()) {
            tenantByPhone.putIfAbsent(Values.phoneKey(t.getPhone()), t);
        }
        Map<String, String> addressOf = new HashMap<>();
        for (ImportChecker.RowResult r : review.rows()) {
            if (r.parsed() != null && r.parsed().address() != null) {
                addressOf.putIfAbsent(r.parsed().propertyKey(), r.parsed().address());
            }
        }

        int newProperties = 0, newSpaces = 0, newTenants = 0, newLeases = 0, newPayments = 0;
        for (ImportChecker.RowResult r : review.rows()) {
            ImportChecker.Parsed p = r.parsed();
            if (!r.included() || p == null) {
                continue;
            }
            // Property
            Property property = propertyByKey.get(p.propertyKey());
            if (property == null) {
                PropertyForm f = new PropertyForm();
                f.setName(p.propertyName());
                f.setAddress(addressOf.get(p.propertyKey()));
                f.setCity(p.city());
                f.setType(p.type());
                if (p.type() == PropertyType.HOUSE) {
                    f.setHouseRent(p.rent());
                }
                property = propertyService.create(f);
                propertyByKey.put(p.propertyKey(), property);
                newProperties++;
                if (p.type() == PropertyType.HOUSE) {
                    unitByKey.put(p.spaceKey(), propertyService.wholeSpace(property.getId()));
                    newSpaces++;
                }
            }
            // Space
            Unit unit = unitByKey.get(p.spaceKey());
            if (unit == null) {
                if (p.kind() == SpaceKind.WHOLE) {
                    unit = propertyService.wholeSpace(property.getId());
                } else {
                    UnitForm f = new UnitForm();
                    f.setLabel(p.label());
                    f.setKind(p.kind());
                    if (p.roomType() != null) {
                        f.setRoomType(p.roomType());
                    }
                    f.setDefaultRent(p.rent());
                    unit = propertyService.addUnit(property.getId(), f);
                    newSpaces++;
                }
                unitByKey.put(p.spaceKey(), unit);
            }
            if (!p.hasTenant()) {
                continue;
            }
            // Tenant
            Tenant tenant = tenantByPhone.get(p.phoneKey());
            if (tenant == null) {
                TenantForm f = new TenantForm();
                f.setFullName(p.tenantName());
                f.setPhone(p.phone());
                f.setEmail(p.email());
                f.setPreferredLocale(p.language());
                tenant = tenantService.create(f);
                tenantByPhone.put(p.phoneKey(), tenant);
                newTenants++;
            }
            // Lease, and what has been paid so far as one opening payment
            LeaseForm lf = new LeaseForm();
            lf.setUnitId(unit.getId());
            lf.setTenantId(tenant.getId());
            lf.setStartDate(p.start());
            lf.setMonthlyRent(p.rent());
            lf.setCycleMonths(p.cycle());
            lf.setUpfrontAmount(null);
            Lease lease = leaseService.create(lf);
            newLeases++;
            BigDecimal total = p.totalPaid();
            if (total != null && total.signum() > 0) {
                PaymentForm pf = new PaymentForm();
                pf.setAmount(total);
                pf.setPaidOn(p.paidOn());
                pf.setMethod(p.method());
                pf.setReference(p.reference());
                pf.setNotes("Imported");
                leaseService.recordPayment(lease.getId(), pf);
                newPayments++;
            }
        }
        log.info("Import saved: {} properties, {} spaces, {} tenants, {} leases", newProperties, newSpaces, newTenants, newLeases);
        return new Outcome(newProperties, newSpaces, newTenants, newLeases, newPayments);
    }
}
