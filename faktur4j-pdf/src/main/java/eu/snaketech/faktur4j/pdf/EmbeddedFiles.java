package eu.snaketech.faktur4j.pdf;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.apache.pdfbox.pdmodel.PDDocumentCatalog;
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary;
import org.apache.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode;
import org.apache.pdfbox.pdmodel.common.PDNameTreeNode;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;

/** The files embedded in a PDF, and which of them are invoices. */
final class EmbeddedFiles {

    /**
     * The names an embedded invoice can have, the current ones first: Factur-X and ZUGFeRD 2.1 and
     * later, the XRECHNUNG profile, ZUGFeRD 2.0 and ZUGFeRD 1.
     */
    static final List<String> INVOICE_NAMES = Arrays.asList(
            "factur-x.xml", "xrechnung.xml", "zugferd-invoice.xml");

    private EmbeddedFiles() {
    }

    /** Returns all files of the name tree by their names, however deep the tree is. */
    static Map<String, PDComplexFileSpecification> all(PDDocumentCatalog catalog) throws IOException {
        Map<String, PDComplexFileSpecification> files = new TreeMap<String, PDComplexFileSpecification>();
        PDDocumentNameDictionary names = catalog.getNames();
        if (names != null && names.getEmbeddedFiles() != null) {
            collect(names.getEmbeddedFiles(), files, 0);
        }
        return files;
    }

    private static void collect(PDNameTreeNode<PDComplexFileSpecification> node,
            Map<String, PDComplexFileSpecification> files, int depth) throws IOException {
        if (depth > 32) {
            throw new IOException("The tree of embedded files is nested too deeply.");
        }
        Map<String, PDComplexFileSpecification> names = node.getNames();
        if (names != null) {
            files.putAll(names);
        }
        List<PDNameTreeNode<PDComplexFileSpecification>> kids = node.getKids();
        if (kids != null) {
            for (PDNameTreeNode<PDComplexFileSpecification> kid : kids) {
                collect(kid, files, depth + 1);
            }
        }
    }

    /** Replaces the name tree by a flat one with the given files. */
    static void replace(PDDocumentCatalog catalog, Map<String, PDComplexFileSpecification> files) {
        PDDocumentNameDictionary names = catalog.getNames();
        if (names == null) {
            names = new PDDocumentNameDictionary(catalog);
            catalog.setNames(names);
        }
        PDEmbeddedFilesNameTreeNode tree = new PDEmbeddedFilesNameTreeNode();
        tree.setNames(files);
        names.setEmbeddedFiles(tree);
    }

    /**
     * Returns the position of the best of the names of a file in {@link #INVOICE_NAMES}, or -1 if
     * none of them is the name of an invoice.
     */
    static int rank(String name, PDComplexFileSpecification file) {
        int best = -1;
        for (String candidate : new String[] {name, file.getFileUnicode(), file.getFile()}) {
            int rank = candidate == null ? -1 : INVOICE_NAMES.indexOf(candidate.trim().toLowerCase(Locale.ROOT));
            if (rank >= 0 && (best < 0 || rank < best)) {
                best = rank;
            }
        }
        return best;
    }
}
