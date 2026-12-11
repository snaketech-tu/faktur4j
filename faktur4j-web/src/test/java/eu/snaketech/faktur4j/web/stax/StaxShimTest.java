package eu.snaketech.faktur4j.web.stax;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.core.io.XmlIo;
import eu.snaketech.faktur4j.pdf.check.HybridPdfCheck;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Keeps the StAX of this package in step with what the faktur4j modules that the browser checker
 * compiles use of {@code javax.xml.stream}, on the JVM, before TeaVM sees it.
 */
class StaxShimTest {

    private static final String STAX = "javax/xml/stream/";
    private static final String SHIM = "eu/snaketech/faktur4j/web/stax/";
    private static final List<String> PRIMITIVES = Arrays.asList(
            "boolean", "byte", "char", "short", "int", "long", "float", "double", "void");

    /** The constants have the values of the JDK, so that code compiled against the JDK means the same here. */
    @Test
    void theConstantsHaveTheValuesOfTheJdk() throws ReflectiveOperationException {
        for (Class<?>[] pair : new Class<?>[][] {
                {javax.xml.stream.XMLInputFactory.class, XMLInputFactory.class},
                {javax.xml.stream.XMLStreamConstants.class, XMLStreamConstants.class}}) {
            int compared = 0;
            for (Field field : pair[0].getFields()) {
                if (Modifier.isStatic(field.getModifiers()) && Modifier.isFinal(field.getModifiers())
                        && (field.getType() == String.class || field.getType() == int.class)) {
                    Field shim = pair[1].getField(field.getName());
                    assertThat(shim.get(null)).as(pair[1].getSimpleName() + "." + field.getName())
                            .isEqualTo(field.get(null));
                    compared++;
                }
            }
            assertThat(compared).as(pair[0].getName()).isGreaterThan(5);
        }
    }

    /**
     * Every class, method and field of {@code javax.xml.stream} that the compiled classes of
     * faktur4j-core, faktur4j-cii and faktur4j-pdf refer to exists in this package, with the same
     * signature once the package is replaced. Constants are not referred to: javac copies their
     * values into the classes that use them.
     */
    @Test
    void everyReferenceToStaxHasItsCounterpartHere() throws IOException, URISyntaxException {
        Set<String> references = new TreeSet<>();
        Set<Path> locations = new LinkedHashSet<>();
        for (Class<?> type : new Class<?>[] {XmlIo.class, CiiReader.class, HybridPdfCheck.class}) {
            locations.add(Paths.get(type.getProtectionDomain().getCodeSource().getLocation().toURI()));
        }
        for (Path location : locations) {
            for (byte[] classFile : classFiles(location)) {
                references.addAll(staxReferences(classFile));
            }
        }
        assertThat(references).as("XmlIo reads with StAX")
                .anyMatch(r -> r.startsWith("javax/xml/stream/XMLInputFactory"));

        List<String> missing = new ArrayList<>();
        for (String reference : references) {
            if (!exists(reference)) {
                missing.add(reference);
            }
        }
        assertThat(missing).as("references to javax.xml.stream that eu.snaketech.faktur4j.web.stax lacks")
                .isEmpty();
    }

    @Test
    void theCheckFindsWhatIsMissing() {
        assertThat(exists("javax/xml/stream/XMLStreamReader")).isTrue();
        assertThat(exists("javax/xml/stream/XMLStreamReader.getLocalName()Ljava/lang/String;")).isTrue();
        assertThat(exists("javax/xml/stream/XMLInputFactory.newInstance()Ljavax/xml/stream/XMLInputFactory;"))
                .isTrue();
        assertThat(exists("javax/xml/stream/XMLInputFactory#IS_COALESCING")).isTrue();
        assertThat(exists("javax/xml/stream/XMLEventReader")).isFalse();
        assertThat(exists("javax/xml/stream/XMLStreamReader.getElementText()Ljava/lang/String;")).isFalse();
        assertThat(exists("javax/xml/stream/XMLStreamReader.getLocalName()I")).isFalse();
        assertThat(exists("javax/xml/stream/XMLInputFactory#SOMETHING")).isFalse();
    }

    /** Whether a class ({@code a/B}), field ({@code a/B#NAME}) or method ({@code a/B.name(descriptor)}) exists here. */
    private static boolean exists(String reference) {
        String shim = SHIM + reference.substring(STAX.length());
        int field = shim.indexOf('#');
        int method = shim.indexOf('.');
        String owner = shim.substring(0, field >= 0 ? field : method >= 0 ? method : shim.length());
        Class<?> type;
        try {
            type = Class.forName(owner.replace('/', '.'));
        } catch (ClassNotFoundException e) {
            return false;
        }
        if (field >= 0) {
            try {
                type.getField(shim.substring(field + 1));
                return true;
            } catch (NoSuchFieldException e) {
                return false;
            }
        }
        if (method < 0) {
            return true;
        }
        String name = shim.substring(method + 1, shim.indexOf('('));
        String descriptor = shim.substring(shim.indexOf('(')).replace("L" + STAX, "L" + SHIM);
        if (name.equals("<init>")) {
            return Stream.of(type.getDeclaredConstructors())
                    .anyMatch(c -> descriptor.equals(descriptor(c.getParameterTypes(), void.class)));
        }
        List<Method> methods = new ArrayList<>();
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            methods.addAll(Arrays.asList(c.getDeclaredMethods()));
        }
        methods.addAll(Arrays.asList(type.getMethods()));
        return methods.stream().anyMatch(m -> m.getName().equals(name)
                && descriptor.equals(descriptor(m.getParameterTypes(), m.getReturnType())));
    }

    private static String descriptor(Class<?>[] parameters, Class<?> result) {
        StringBuilder out = new StringBuilder("(");
        for (Class<?> parameter : parameters) {
            out.append(descriptor(parameter));
        }
        return out.append(')').append(descriptor(result)).toString();
    }

    private static String descriptor(Class<?> type) {
        if (type.isArray()) {
            return type.getName().replace('.', '/');
        }
        if (type.isPrimitive()) {
            return String.valueOf("ZBCSIJFDV".charAt(PRIMITIVES.indexOf(type.getName())));
        }
        return "L" + type.getName().replace('.', '/') + ";";
    }

    private static List<byte[]> classFiles(Path location) throws IOException {
        List<byte[]> files = new ArrayList<>();
        if (Files.isDirectory(location)) {
            try (Stream<Path> paths = Files.walk(location)) {
                for (Path path : (Iterable<Path>) paths.filter(p -> p.toString().endsWith(".class"))::iterator) {
                    files.add(Files.readAllBytes(path));
                }
            }
            return files;
        }
        try (JarFile jar = new JarFile(new File(location.toString()))) {
            for (Enumeration<JarEntry> entries = jar.entries(); entries.hasMoreElements();) {
                JarEntry entry = entries.nextElement();
                if (entry.getName().endsWith(".class")) {
                    try (InputStream in = jar.getInputStream(entry)) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buffer = new byte[8192];
                        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                            out.write(buffer, 0, n);
                        }
                        files.add(out.toByteArray());
                    }
                }
            }
        }
        return files;
    }

    /**
     * The classes, fields ({@code owner#name}) and methods ({@code owner.name(descriptor)}) of
     * {@code javax.xml.stream} that a class file refers to, read from its constant pool.
     */
    static Set<String> staxReferences(byte[] classFile) throws IOException {
        DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(classFile));
        if (in.readInt() != 0xCAFEBABE) {
            throw new IOException("Not a class file");
        }
        in.readUnsignedShort();
        in.readUnsignedShort();
        int count = in.readUnsignedShort();
        int[] tags = new int[count];
        int[] first = new int[count];
        int[] second = new int[count];
        String[] texts = new String[count];
        for (int i = 1; i < count; i++) {
            int tag = in.readUnsignedByte();
            tags[i] = tag;
            switch (tag) {
                case 1:
                    texts[i] = in.readUTF();
                    break;
                case 7:
                case 8:
                case 16:
                case 19:
                case 20:
                    first[i] = in.readUnsignedShort();
                    break;
                case 9:
                case 10:
                case 11:
                case 12:
                case 17:
                case 18:
                    first[i] = in.readUnsignedShort();
                    second[i] = in.readUnsignedShort();
                    break;
                case 3:
                case 4:
                    in.readInt();
                    break;
                case 5:
                case 6:
                    in.readLong();
                    i++;
                    break;
                case 15:
                    in.readUnsignedByte();
                    in.readUnsignedShort();
                    break;
                default:
                    throw new IOException("Unknown constant pool tag " + tag);
            }
        }
        Set<String> references = new TreeSet<>();
        for (int i = 1; i < count; i++) {
            if (tags[i] == 7 && texts[first[i]].startsWith(STAX)) {
                references.add(texts[first[i]]);
            } else if (tags[i] == 9 || tags[i] == 10 || tags[i] == 11) {
                String owner = texts[first[first[i]]];
                if (owner.startsWith(STAX)) {
                    int nameAndType = second[i];
                    String name = texts[first[nameAndType]];
                    String type = texts[second[nameAndType]];
                    references.add(tags[i] == 9 ? owner + "#" + name : owner + "." + name + type);
                }
            }
        }
        return references;
    }
}
