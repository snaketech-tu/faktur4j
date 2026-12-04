package eu.snaketech.faktur4j.pdf;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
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

    static final COSName AF = COSName.getPDFName("AF");

    private EmbeddedFiles() {
    }

    /** Returns all files of the name tree by their names, however deep the tree is. */
    static Map<String, PDComplexFileSpecification> all(PDDocumentCatalog catalog) throws IOException {
        Map<String, PDComplexFileSpecification> files = new TreeMap<String, PDComplexFileSpecification>();
        PDDocumentNameDictionary names = catalog.getNames();
        if (names != null && names.getEmbeddedFiles() != null) {
            collect(names.getEmbeddedFiles(), files, 0);
        }
        associated(catalog, files);
        return files;
    }

    /**
     * Adds the files that the catalog lists as associated files but that are missing in the name
     * tree. PDF/A-3 wants them in both places, but not every writer does that.
     */
    private static void associated(PDDocumentCatalog catalog, Map<String, PDComplexFileSpecification> files) {
        COSArray array = catalog.getCOSObject().getCOSArray(AF);
        if (array == null) {
            return;
        }
        Set<COSDictionary> known = Collections.newSetFromMap(new IdentityHashMap<COSDictionary, Boolean>());
        for (PDComplexFileSpecification file : files.values()) {
            known.add(file.getCOSObject());
        }
        for (int i = 0; i < array.size(); i++) {
            COSBase item = array.getObject(i);
            if (item instanceof COSDictionary && !known.contains(item)) {
                PDComplexFileSpecification file = new PDComplexFileSpecification((COSDictionary) item);
                String name = file.getFileUnicode() != null ? file.getFileUnicode() : file.getFile();
                if (name != null && !files.containsKey(name)) {
                    files.put(name, file);
                }
            }
        }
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
