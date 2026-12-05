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
 * EN 16931 and then cut down. The lists come from the XML schemas of Factur-X 1.09.2; a test checks
 * them against the official files.
 */
final class CiiProfiles {

    private static final Map<Profile, Set<String>> ALLOWED = new EnumMap<>(Profile.class);

    static {
        for (Profile profile : new Profile[] {Profile.MINIMUM, Profile.BASIC_WL, Profile.BASIC}) {
            ALLOWED.put(profile, load(profile.name() + ".txt"));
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
     * Returns a copy of a document with only the elements and attributes the profile allows. For a
     * profile that is not restricted, the document itself is returned.
     */
    static XmlElement prune(XmlElement root, Profile profile) {
        Set<String> paths = ALLOWED.get(profile);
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
