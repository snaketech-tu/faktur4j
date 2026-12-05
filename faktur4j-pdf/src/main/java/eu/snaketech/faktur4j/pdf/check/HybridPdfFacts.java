package eu.snaketech.faktur4j.pdf.check;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * What a check of a hybrid invoice needs to know about the PDF: its embedded files, its XMP
 * metadata and the text of its pages.
 *
 * <p>{@link eu.snaketech.faktur4j.pdf.HybridPdfInspector} collects these facts with PDFBox.
 * Other environments, such as the browser checker that reads the PDF with pdf.js, collect them in
 * their own way and run the same checks on them. Facts that an environment cannot see, such as the relationship of an embedded
 * file, are left {@code null} and then not checked.
 *
 * <p>Instances are immutable; the byte arrays are not copied.
 */
public final class HybridPdfFacts {

    private final List<EmbeddedFile> files;
    private final byte[] xmp;
    private final String visibleText;

    private HybridPdfFacts(Builder builder) {
        this.files = Collections.unmodifiableList(new ArrayList<>(builder.files));
        this.xmp = builder.xmp;
        this.visibleText = builder.visibleText;
    }

    /**
     * Starts a set of facts.
     *
     * @return a builder with no files, no metadata and no text
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns the embedded files.
     *
     * @return the files, in the order they were added; cannot be modified
     */
    public List<EmbeddedFile> files() {
        return files;
    }

    /**
     * Returns the XMP metadata of the document.
     *
     * @return the metadata stream, or {@code null} if the document has none
     */
    public byte[] xmp() {
        return xmp;
    }

    /**
     * Returns the text of the pages.
     *
     * @return the text of all pages in reading order; empty if the pages have no text
     */
    public String visibleText() {
        return visibleText;
    }

    /** Builds {@link HybridPdfFacts}. */
    public static final class Builder {

        private final List<EmbeddedFile> files = new ArrayList<>();
        private byte[] xmp;
        private String visibleText = "";

        private Builder() {
        }

        /**
         * Adds an embedded file.
         *
         * @param file the file
         * @return this builder
         * @throws NullPointerException if the file is {@code null}
         */
        public Builder file(EmbeddedFile file) {
            files.add(Objects.requireNonNull(file, "File must not be null"));
            return this;
        }

        /**
         * Sets the XMP metadata of the document.
         *
         * @param metadata the metadata stream, or {@code null} if the document has none
         * @return this builder
         */
        public Builder xmp(byte[] metadata) {
            this.xmp = metadata;
            return this;
        }

        /**
         * Sets the text of the pages.
         *
         * @param text the text of all pages in reading order
         * @return this builder
         * @throws NullPointerException if the text is {@code null}
         */
        public Builder visibleText(String text) {
            this.visibleText = Objects.requireNonNull(text, "Text must not be null");
            return this;
        }

        /**
         * Builds the facts.
         *
         * @return the facts
         */
        public HybridPdfFacts build() {
            return new HybridPdfFacts(this);
        }
    }

    /** A file embedded in the PDF. */
    public static final class EmbeddedFile {

        private final String name;
        private final byte[] content;
        private final String relationship;
        private final String mimeType;

        private EmbeddedFile(String name, byte[] content, String relationship, String mimeType) {
            this.name = name;
            this.content = content;
            this.relationship = relationship;
            this.mimeType = mimeType;
        }

        /**
         * Describes an embedded file.
         *
         * @param name the name of the file
         * @param content the content, or {@code null} if the file specification has no stream or
         *     the content was not read
         * @param relationship the value of {@code /AFRelationship} without the slash, such as
         *     {@code Alternative}; {@code null} if it is missing or cannot be seen
         * @param mimeType the {@code /Subtype} of the stream as a MIME type, such as
         *     {@code text/xml}; {@code null} if it is missing or cannot be seen
         * @return the file
         * @throws NullPointerException if the name is {@code null}
         */
        public static EmbeddedFile of(String name, byte[] content, String relationship, String mimeType) {
            return new EmbeddedFile(Objects.requireNonNull(name, "Name must not be null"), content, relationship,
                    mimeType);
        }

        /**
         * Returns the name.
         *
         * @return the name of the file
         */
        public String name() {
            return name;
        }

        /**
         * Returns the content.
         *
         * @return the content, or {@code null} if the file specification has no stream or the
         *     content was not read
         */
        public byte[] content() {
            return content;
        }

        /**
         * Returns the relationship of the file to the document.
         *
         * @return such as {@code Alternative}, or {@code null} if unknown
         */
        public String relationship() {
            return relationship;
        }

        /**
         * Returns the MIME type.
         *
         * @return such as {@code text/xml}, or {@code null} if unknown
         */
        public String mimeType() {
            return mimeType;
        }
    }
}
