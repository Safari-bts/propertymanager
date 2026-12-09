package com.brightsafari.propertymanager.importer;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/** What was read from an uploaded file, kept in the landlord's session until they import or cancel it. */
@Data
public class ImportDraft implements Serializable {

    public enum Source {
        /** Our own spreadsheet template, read directly. */
        TEMPLATE,
        /** Any other file, read by Claude. */
        CLAUDE
    }

    private String fileName;
    private Source source;
    /** Claude's own short remark about the file (what it could not read, assumptions made); may be blank. */
    private String note = "";
    private List<ImportRow> rows = new ArrayList<>();
}
