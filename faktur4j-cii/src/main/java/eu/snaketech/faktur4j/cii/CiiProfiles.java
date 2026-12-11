package eu.snaketech.faktur4j.cii;

import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.model.Profile;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The elements that the profiles MINIMUM, BASIC WL and BASIC of Factur-X and ZUGFeRD allow, and the
 * pruning of a written document down to them.
 *
 * <p>The three profiles are subsets of the EN 16931 profile, so their documents are written as for
 * EN 16931 and then cut down. The elements come from the XML schemas of Factur-X 1.09.2. Since the
 * schemas share their types between contexts, they allow some elements that the Schematron of the
 * profile then reports as "not used in the given context", such as the postal address of the buyer
 * in MINIMUM; a second list per profile holds those, and they are left out as well. Tests check both
 * lists against the official files.
 */
final class CiiProfiles {

    /** The paths the schema of a profile allows. */
    private static final Map<Profile, Set<String>> ALLOWED = new EnumMap<>(Profile.class);
    /** The paths the Schematron of a profile marks as not used. */
    private static final Map<Profile, Set<String>> NOT_USED = new EnumMap<>(Profile.class);
    /** The paths the writer keeps: allowed and not marked as not used. */
    private static final Map<Profile, Set<String>> KEPT = new EnumMap<>(Profile.class);

    static {
        for (Profile profile : new Profile[] {Profile.MINIMUM, Profile.BASIC_WL, Profile.BASIC}) {
            Set<String> allowed = load(profile.name() + ".txt");
            Set<String> notUsed = load(profile.name() + "-not-used.txt");
            Set<String> kept = new HashSet<>(allowed);
            kept.removeAll(notUsed);
            ALLOWED.put(profile, allowed);
            NOT_USED.put(profile, notUsed);
            KEPT.put(profile, Collections.unmodifiableSet(kept));
        }
    }

    private CiiProfiles() {
    }

    /**
     * Tells whether a profile allows fewer elements than the EN 16931 profile, so that the writer has
     * to leave some out.
     */
    static boolean isRestricted(Profile profile) {
        return ALLOWED.containsKey(profile);
    }

    /**
     * Returns the paths of the elements and attributes a restricted profile allows, such as
     * {@code rsm:CrossIndustryInvoice/rsm:ExchangedDocument/ram:ID/@schemeID}.
     */
    static Set<String> allowed(Profile profile) {
        Set<String> paths = ALLOWED.get(profile);
        return paths == null ? Collections.<String>emptySet() : paths;
    }

    /**
     * Returns the paths of the elements and attributes that the Schematron of a restricted profile
     * marks as not used, although its schema allows them. An element on the list is left out with
     * all its content.
     */
    static Set<String> notUsed(Profile profile) {
        Set<String> paths = NOT_USED.get(profile);
        return paths == null ? Collections.<String>emptySet() : paths;
    }

    /**
     * Tells whether the documents of a profile can hold an element or attribute: always for a
     * profile that is not restricted, otherwise when its schema allows the path and its Schematron
     * does not mark it as not used.
     */
    static boolean keeps(Profile profile, String path) {
        Set<String> paths = KEPT.get(profile);
        return paths == null || paths.contains(path);
    }

    /**
     * Returns a copy of a document with only the elements and attributes the profile allows and
     * does not mark as not used. For a profile that is not restricted, the document itself is
     * returned.
     */
    static XmlElement prune(XmlElement root, Profile profile) {
        Set<String> paths = KEPT.get(profile);
        if (paths == null) {
            return root;
        }
        XmlElement copy = copy(root, root.name(), paths);
        return copy == null ? XmlElement.of(root.name(), root.namespace()) : copy;
    }

    private static XmlElement copy(XmlElement element, String path, Set<String> paths) {
        if (!paths.contains(path) || element.isEmpty()) {
            return null;
        }
        XmlElement copy = XmlElement.of(element.name(), element.namespace());
        for (Map.Entry<String, String> attribute : element.attributes().entrySet()) {
            if (paths.contains(path + "/@" + attribute.getKey())) {
                copy.attribute(attribute.getKey(), attribute.getValue());
            }
        }
        copy.text(element.rawText());
        for (XmlElement child : element.children()) {
            XmlElement kept = copy(child, path + "/" + child.name(), paths);
            if (kept != null) {
                copy.add(kept);
            }
        }
        if (copy.isEmpty()) {
            if (!element.isKept()) {
                // All its content is in elements the profile does not allow: leave it out, as the
                // writer would have left it out without that content.
                return null;
            }
            // The schema requires it even without content, so the writer kept it.
            copy.keep();
        }
        return copy;
    }

    private static Set<String> load(String name) {
        Set<String> paths = new HashSet<>();
        try (InputStream in = CiiProfiles.class.getResourceAsStream("profiles/" + name)) {
            if (in == null) {
                throw new IllegalStateException("The resource profiles/" + name + " is missing.");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                String path = line.trim();
                if (!path.isEmpty() && !path.startsWith("#")) {
                    paths.add(path);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Collections.unmodifiableSet(paths);
    }
}
