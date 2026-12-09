package com.brightsafari.propertymanager.importer;

/** Reads a landlord's own file (any layout) into import rows. The real one uses Claude; tests use a fake. */
public interface PortfolioReader {

    /** What is sent: a PDF or image as-is, or the text taken out of a spreadsheet or Word file. */
    record Input(ImportFiles.Kind kind, String fileName, byte[] bytes, String mediaType, String text) {

        public static Input ofText(ImportFiles.Kind kind, String fileName, String text) {
            return new Input(kind, fileName, null, null, text);
        }

        public static Input ofFile(ImportFiles.Kind kind, String fileName, byte[] bytes, String mediaType) {
            return new Input(kind, fileName, bytes, mediaType, null);
        }
    }

    /**
     * @throws ReadUnavailableException when Claude is not configured, busy or offline, or cannot read the file;
     *         the message key says which, for the landlord.
     */
    ExtractedPortfolio read(Input input);

    class ReadUnavailableException extends RuntimeException {
        private final String messageKey;

        public ReadUnavailableException(String messageKey, String detail, Throwable cause) {
            super(detail, cause);
            this.messageKey = messageKey;
        }

        public String messageKey() {
            return messageKey;
        }
    }
}
