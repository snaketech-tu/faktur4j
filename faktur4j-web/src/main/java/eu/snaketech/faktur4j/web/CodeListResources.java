package eu.snaketech.faktur4j.web;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.teavm.extension.spi.resources.DefaultResourcesPolicy;

/**
 * Tells TeaVM to put the code lists of faktur4j-core into the JavaScript, so that
 * {@code Class.getResourceAsStream} finds them in the browser: the source lists with their names,
 * and the codes that the code list rules of EN16931 allow.
 *
 * <p>Runs inside the TeaVM compiler, not in the browser.
 */
public final class CodeListResources extends DefaultResourcesPolicy {

    private static final String CODE_LIST = "eu.snaketech.faktur4j.core.codes.CodeList";
    private static final String DIRECTORY = "eu/snaketech/faktur4j/core/codes/";
    private static final String EN16931_CODE_LISTS = "eu.snaketech.faktur4j.core.rules.En16931CodeLists";
    private static final String EN16931_CODE_LIST_FILE =
            "eu/snaketech/faktur4j/core/rules/en16931-code-lists.properties";

    /** Creates the policy; TeaVM finds it as a service. */
    public CodeListResources() {
        // Nothing to set up.
    }

    /**
     * Returns the code list files if the code lists are used.
     *
     * @param classes the names of the classes that the program uses
     * @return the resource names of the code lists, or none
     */
    @Override
    public String[] supplyResources(Collection<? extends String> classes) {
        List<String> names = new ArrayList<>();
        if (classes.contains(EN16931_CODE_LISTS)) {
            names.add(EN16931_CODE_LIST_FILE);
        }
        if (!classes.contains(CODE_LIST)) {
            return names.toArray(new String[0]);
        }
        int before = names.size();
        try {
            Enumeration<URL> roots = environment().classLoader().getResources(DIRECTORY);
            while (roots.hasMoreElements()) {
                collect(roots.nextElement(), names);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list the code lists", e);
        }
        if (names.size() == before) {
            throw new IllegalStateException("No code lists found under " + DIRECTORY);
        }
        return names.toArray(new String[0]);
    }

    private static void collect(URL root, List<String> names) throws IOException {
        if ("jar".equals(root.getProtocol())) {
            JarURLConnection connection = (JarURLConnection) root.openConnection();
            connection.setUseCaches(false);
            try (JarFile jar = connection.getJarFile()) {
                Enumeration<JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    String name = entries.nextElement().getName();
                    if (name.startsWith(DIRECTORY) && name.endsWith(".tsv")) {
                        names.add(name);
                    }
                }
            }
        } else if ("file".equals(root.getProtocol())) {
            File[] files;
            try {
                files = new File(root.toURI()).listFiles();
            } catch (URISyntaxException e) {
                throw new IOException(e);
            }
            if (files != null) {
                for (File file : files) {
                    if (file.getName().endsWith(".tsv")) {
                        names.add(DIRECTORY + file.getName());
                    }
                }
            }
        }
    }
}
