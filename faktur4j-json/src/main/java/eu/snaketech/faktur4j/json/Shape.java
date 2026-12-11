package eu.snaketech.faktur4j.json;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.types.DecimalValue;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Describes how one class of the invoice model looks in JSON: its properties in order, each with
 * its business term, its JSON type and how to get it from the model object, and how to make the
 * model object from the values read.
 *
 * <p>The writer, the reader and the JSON Schema are all derived from these descriptions, so they
 * agree on the form: a property that is not required may be {@code null}, which the schema allows
 * with a {@code "null"} type. What a value type checks beyond its form, such as the number of
 * digits of an amount, is left out of the schema, like the business rules.
 *
 * @param <T> the model class
 */
final class Shape<T> {

    /**
     * The decimal strings that the value types read: {@code xs:decimal} with optional white space
     * around it, as in XML.
     */
    private static final String DECIMAL_PATTERN = "^[ \\t\\n\\r]*[+-]?([0-9]+([.][0-9]*)?|[.][0-9]+)[ \\t\\n\\r]*$";
    /**
     * The form of a date. The schema gives it as a pattern too, since many validators take the
     * format {@code date} as a mere annotation.
     */
    private static final String DATE_PATTERN = "^[0-9]{4}-[0-9]{2}-[0-9]{2}$";
    private static final Pattern DATE = Pattern.compile(DATE_PATTERN);
    /** The largest exponent of a JSON number that is read; no amount or quantity comes near it. */
    private static final int MAX_EXPONENT = 100;

    private final String name;
    private final String term;
    private final String title;
    private final List<Property<T>> properties;
    private final Function<Values, T> factory;

    private Shape(Builder<T> builder, Function<Values, T> factory) {
        this.name = builder.name;
        this.term = builder.term;
        this.title = builder.title;
        this.properties = Collections.unmodifiableList(new ArrayList<>(builder.properties));
        this.factory = factory;
    }

    /**
     * Starts the description of a model class.
     *
     * @param name the name of the definition in the JSON Schema
     * @param term the business group, or {@code null}
     * @param title what the class stands for
     */
    static <T> Builder<T> named(String name, String term, String title) {
        return new Builder<>(name, term, title);
    }

    String name() {
        return name;
    }

    List<Property<T>> properties() {
        return properties;
    }

    /** Returns the JSON object of a model object; properties without a value are left out. */
    Map<String, Object> toJson(T value) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Property<T> property : properties) {
            Object json = property.toJson(property.getter.apply(value));
            if (json != null) {
                result.put(property.name, json);
            }
        }
        return result;
    }

    /**
     * Makes the model object from a JSON value.
     *
     * @param json the parsed JSON value, which must be an object
     * @param path where the value is in the document, for messages
     * @param ignoreUnknown whether properties that the format does not know are ignored
     */
    T fromJson(Object json, String path, boolean ignoreUnknown) {
        if (!(json instanceof Map)) {
            throw new InvoiceFormatException(path + ": expected an object, got " + describe(json) + ".");
        }
        Map<?, ?> object = (Map<?, ?>) json;
        Map<String, Object> values = new HashMap<>();
        int known = 0;
        for (Property<T> property : properties) {
            Object member = object.get(property.name);
            if (object.containsKey(property.name)) {
                known++;
            }
            if (member != null) {
                values.put(property.name, property.fromJson(member, path + "." + property.name, ignoreUnknown));
            } else if (property.required) {
                throw new InvoiceFormatException(path + ": the property \"" + property.name + "\" is required.");
            }
        }
        if (!ignoreUnknown && known < object.size()) {
            for (Object key : object.keySet()) {
                if (property(String.valueOf(key)) == null) {
                    throw new InvoiceFormatException(path + ": unknown property \"" + key + "\"" + hint(key) + ".");
                }
            }
        }
        try {
            return factory.apply(new Values(values));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw failure(path, e);
        }
    }

    /** Puts the place in front of the message of a value type and ends it with a full stop. */
    static InvoiceFormatException failure(String path, RuntimeException cause) {
        String message = String.valueOf(cause.getMessage());
        return new InvoiceFormatException(path + ": " + message + (message.endsWith(".") ? "" : "."), cause);
    }

    private Property<T> property(String propertyName) {
        for (Property<T> property : properties) {
            if (property.name.equals(propertyName)) {
                return property;
            }
        }
        return null;
    }

    /** Helps with the most common mistake: the right name in the wrong case. */
    private String hint(Object key) {
        for (Property<T> property : properties) {
            if (property.name.equalsIgnoreCase(String.valueOf(key))) {
                return ", did you mean \"" + property.name + "\"";
            }
        }
        return "";
    }

    /** Returns the JSON Schema of the object and collects the shapes it refers to. */
    Map<String, Object> schema(Map<String, Shape<?>> referenced) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("description", describe(term, title));
        Map<String, Object> members = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        for (Property<T> property : properties) {
            Map<String, Object> member = new LinkedHashMap<>();
            member.put("description", describe(property.term, property.title));
            member.putAll(property.required ? property.schema : orNull(property.schema));
            if (property.shape != null && referenced.put(property.shape.name, property.shape) == null) {
                property.shape.schema(referenced);
            }
            members.put(property.name, member);
            if (property.required) {
                required.add(property.name);
            }
        }
        schema.put("properties", members);
        if (!required.isEmpty()) {
            schema.put("required", required);
        }
        schema.put("additionalProperties", Boolean.FALSE);
        return schema;
    }

    /** Returns a schema that also allows {@code null}, as the reader does for a property that is not required. */
    static Map<String, Object> orNull(Map<String, Object> schema) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (schema.containsKey("$ref")) {
            result.put("anyOf", Arrays.asList(schema, Builder.type("null")));
            return result;
        }
        for (Map.Entry<String, Object> entry : schema.entrySet()) {
            Object value = entry.getValue();
            if (entry.getKey().equals("type") || entry.getKey().equals("enum")) {
                List<Object> values = new ArrayList<>();
                if (value instanceof List) {
                    values.addAll((List<?>) value);
                } else {
                    values.add(value);
                }
                values.add(entry.getKey().equals("type") ? "null" : null);
                value = values;
            }
            result.put(entry.getKey(), value);
        }
        return result;
    }

    private static String describe(String term, String title) {
        return term == null ? title : term + ": " + title;
    }

    static String describe(Object json) {
        if (json == null) {
            return "null";
        }
        if (json instanceof Map) {
            return "an object";
        }
        if (json instanceof List) {
            return "an array";
        }
        if (json instanceof String) {
            return "a string";
        }
        if (json instanceof Boolean) {
            return "a boolean";
        }
        if (json instanceof BigDecimal || json instanceof BigInteger || json instanceof Long
                || json instanceof Integer || json instanceof Short || json instanceof Byte
                || json instanceof Double || json instanceof Float) {
            return "a number";
        }
        return "a value of " + json.getClass().getName();
    }

    /** One property of a shape. */
    static final class Property<T> {

        final String name;
        final String term;
        final String title;
        final Function<T, Object> getter;
        final Map<String, Object> schema;
        final Shape<?> shape;
        private final Function<Object, Object> write;
        private final Reader read;
        boolean required;

        Property(String name, String term, String title, Function<T, Object> getter, Map<String, Object> schema,
                Shape<?> shape, Function<Object, Object> write, Reader read) {
            this.name = name;
            this.term = term;
            this.title = title;
            this.getter = getter;
            this.schema = schema;
            this.shape = shape;
            this.write = write;
            this.read = read;
        }

        Object toJson(Object value) {
            if (value == null) {
                return null;
            }
            Object json = write.apply(value);
            return json instanceof List && ((List<?>) json).isEmpty() ? null : json;
        }

        Object fromJson(Object json, String path, boolean ignoreUnknown) {
            try {
                return read.read(json, path, ignoreUnknown);
            } catch (IllegalArgumentException | DateTimeParseException e) {
                throw failure(path, e);
            }
        }
    }

    /** Converts a JSON value that is not {@code null} into the model value. */
    interface Reader {
        Object read(Object json, String path, boolean ignoreUnknown);
    }

    /** The values read for one object, by property name. */
    static final class Values {

        private final Map<String, Object> values;

        Values(Map<String, Object> values) {
            this.values = values;
        }

        /** Returns the value of a property, or {@code null} if it was not given. */
        @SuppressWarnings("unchecked")
        <X> X get(String property) {
            return (X) values.get(property);
        }

        /** Returns the entries of a list property; empty if it was not given. */
        @SuppressWarnings("unchecked")
        <X> List<X> list(String property) {
            Object value = values.get(property);
            return value == null ? Collections.<X>emptyList() : (List<X>) value;
        }
    }

    /** Collects the properties of a shape. */
    static final class Builder<T> {

        private final String name;
        private final String term;
        private final String title;
        private final List<Property<T>> properties = new ArrayList<>();

        Builder(String name, String term, String title) {
            this.name = name;
            this.term = term;
            this.title = title;
        }

        Builder<T> string(String property, String propertyTerm, String propertyTitle, Function<T, Object> getter) {
            return add(property, propertyTerm, propertyTitle, getter, type("string"), null, value -> value,
                    (json, path, ignoreUnknown) -> text(json));
        }

        Builder<T> date(String property, String propertyTerm, String propertyTitle, Function<T, Object> getter) {
            Map<String, Object> schema = type("string");
            schema.put("format", "date");
            schema.put("pattern", DATE_PATTERN);
            return add(property, propertyTerm, propertyTitle, getter, schema, null, Object::toString,
                    (json, path, ignoreUnknown) -> {
                        try {
                            String text = text(json);
                            // LocalDate also takes years such as +10000 and -2026, which YYYY-MM-DD does not.
                            if (!DATE.matcher(text).matches()) {
                                throw new DateTimeParseException("not YYYY-MM-DD", text, 0);
                            }
                            return LocalDate.parse(text);
                        } catch (DateTimeParseException e) {
                            throw new IllegalArgumentException("'" + json + "' is not a date of the form "
                                    + "YYYY-MM-DD", e);
                        }
                    });
        }

        /** A decimal number; read from a JSON number or a string, written as a JSON number. */
        Builder<T> decimal(String property, String propertyTerm, String propertyTitle, Function<T, Object> getter,
                Function<String, ? extends DecimalValue<?>> parser) {
            Map<String, Object> schema = new LinkedHashMap<>();
            schema.put("type", Arrays.asList("number", "string"));
            schema.put("pattern", DECIMAL_PATTERN);
            return add(property, propertyTerm, propertyTitle, getter, schema, null,
                    value -> ((DecimalValue<?>) value).toBigDecimal(),
                    (json, path, ignoreUnknown) -> {
                        if (json instanceof String) {
                            return parser.apply((String) json);
                        }
                        BigDecimal number = decimal(json);
                        // The plain form of a number such as 1e999999999 would not fit into memory.
                        if (Math.abs((long) number.scale()) > MAX_EXPONENT) {
                            throw new IllegalArgumentException("the number " + number + " is out of range");
                        }
                        return parser.apply(number.toPlainString());
                    });
        }

        /**
         * Returns a number as a decimal. {@link Json#parse} gives a {@link BigDecimal}; a map that the
         * caller made may hold the other number classes of the JDK.
         */
        private static BigDecimal decimal(Object json) {
            if (json instanceof BigDecimal) {
                return (BigDecimal) json;
            }
            if (json instanceof BigInteger) {
                return new BigDecimal((BigInteger) json);
            }
            if (json instanceof Long || json instanceof Integer || json instanceof Short || json instanceof Byte) {
                return BigDecimal.valueOf(((Number) json).longValue());
            }
            if (json instanceof Double || json instanceof Float) {
                double value = ((Number) json).doubleValue();
                if (Double.isNaN(value) || Double.isInfinite(value)) {
                    throw new IllegalArgumentException("the number " + json + " is out of range");
                }
                // The shortest decimal that gives the same binary number, so 0.1 stays 0.1.
                return new BigDecimal(json.toString());
            }
            throw new IllegalArgumentException("expected a number, got " + describe(json));
        }

        /** A value that is a string in JSON and has its own type in the model. */
        <V> Builder<T> code(String property, String propertyTerm, String propertyTitle, Function<T, V> getter,
                Function<V, String> toText, Function<String, V> parser, String... allowed) {
            Map<String, Object> schema = type("string");
            if (allowed.length > 0) {
                schema.put("enum", Arrays.asList(allowed));
            }
            @SuppressWarnings("unchecked")
            Function<Object, Object> write = value -> toText.apply((V) value);
            return add(property, propertyTerm, propertyTitle, getter::apply, schema, null, write,
                    (json, path, ignoreUnknown) -> parser.apply(text(json)));
        }

        Builder<T> binary(String property, String propertyTerm, String propertyTitle, Function<T, Object> getter) {
            Map<String, Object> schema = type("string");
            schema.put("contentEncoding", "base64");
            return add(property, propertyTerm, propertyTitle, getter, schema, null,
                    value -> Base64.getEncoder().encodeToString((byte[]) value),
                    (json, path, ignoreUnknown) -> {
                        try {
                            // Line breaks are allowed, as many Base64 encoders add them.
                            return Base64.getDecoder().decode(text(json).replaceAll("\\s", ""));
                        } catch (IllegalArgumentException e) {
                            throw new IllegalArgumentException("the value is not valid Base64", e);
                        }
                    });
        }

        <V> Builder<T> object(String property, String propertyTerm, String propertyTitle, Shape<V> shape,
                Function<T, Object> getter) {
            Map<String, Object> schema = new LinkedHashMap<>();
            schema.put("$ref", "#/$defs/" + shape.name);
            @SuppressWarnings("unchecked")
            Function<Object, Object> write = value -> shape.toJson((V) value);
            return add(property, propertyTerm, propertyTitle, getter, schema, shape, write, shape::fromJson);
        }

        <V> Builder<T> list(String property, String propertyTerm, String propertyTitle, Shape<V> shape,
                Function<T, Object> getter) {
            Map<String, Object> items = new LinkedHashMap<>();
            items.put("$ref", "#/$defs/" + shape.name);
            Map<String, Object> schema = type("array");
            schema.put("items", items);
            Function<Object, Object> write = value -> {
                List<Object> result = new ArrayList<>();
                for (Object entry : (List<?>) value) {
                    @SuppressWarnings("unchecked")
                    V typed = (V) entry;
                    result.add(shape.toJson(typed));
                }
                return result;
            };
            return add(property, propertyTerm, propertyTitle, getter, schema, shape, write,
                    (json, path, ignoreUnknown) -> {
                        if (!(json instanceof List)) {
                            throw new IllegalArgumentException("expected an array, got " + describe(json));
                        }
                        List<Object> result = new ArrayList<>();
                        List<?> entries = (List<?>) json;
                        for (int i = 0; i < entries.size(); i++) {
                            result.add(shape.fromJson(entries.get(i), path + "[" + i + "]", ignoreUnknown));
                        }
                        return result;
                    });
        }

        /** Marks the property added last as required. */
        Builder<T> required() {
            properties.get(properties.size() - 1).required = true;
            return this;
        }

        Shape<T> build(Function<Values, T> factory) {
            return new Shape<>(this, factory);
        }

        private Builder<T> add(String property, String propertyTerm, String propertyTitle, Function<T, Object> getter,
                Map<String, Object> schema, Shape<?> shape, Function<Object, Object> write, Reader read) {
            properties.add(new Property<>(property, propertyTerm, propertyTitle, getter, schema, shape, write, read));
            return this;
        }

        static Map<String, Object> type(String type) {
            Map<String, Object> schema = new LinkedHashMap<>();
            schema.put("type", type);
            return schema;
        }

        private static String text(Object json) {
            if (!(json instanceof String)) {
                throw new IllegalArgumentException("expected a string, got " + describe(json));
            }
            return (String) json;
        }
    }
}
