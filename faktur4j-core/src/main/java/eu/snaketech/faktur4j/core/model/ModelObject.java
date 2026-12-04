package eu.snaketech.faktur4j.core.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * The common base of the model classes: value-based equality and a readable {@code toString}.
 *
 * <p>Subclasses list their fields once, in {@link #values()} and {@link #names()}, and get
 * {@code equals}, {@code hashCode} and {@code toString} from here.
 */
abstract class ModelObject {

    ModelObject() {
    }

    /** Returns the values of all fields, in declaration order. */
    abstract Object[] values();

    /** Returns the names of all fields, in the order of {@link #values()}. */
    abstract String[] names();

    /** Returns an unmodifiable copy of a list, sharing the empty list. */
    static <T> List<T> copy(Collection<T> source) {
        return source.isEmpty() ? Collections.<T>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(source));
    }

    /**
     * Tells whether another object is of the same class and has equal values in all fields.
     *
     * @param obj the object to compare with
     * @return {@code true} if both objects are equal
     */
    @Override
    public final boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        return obj != null && getClass() == obj.getClass()
                && Arrays.deepEquals(values(), ((ModelObject) obj).values());
    }

    /**
     * Returns a hash code computed from the values of all fields.
     *
     * @return the hash code
     */
    @Override
    public final int hashCode() {
        return 31 * getClass().getName().hashCode() + Arrays.deepHashCode(values());
    }

    /**
     * Returns the class name and the fields that are set, for debugging.
     *
     * @return for example {@code "Identifier{value=4000001123452, schemeId=0088}"}
     */
    @Override
    public String toString() {
        Object[] values = values();
        String[] names = names();
        StringBuilder text = new StringBuilder(getClass().getSimpleName()).append('{');
        String separator = "";
        for (int i = 0; i < values.length; i++) {
            Object value = values[i];
            if (value != null && !isEmptyList(value)) {
                text.append(separator).append(names[i]).append('=').append(describe(value));
                separator = ", ";
            }
        }
        return text.append('}').toString();
    }

    /** Returns the text that {@link #toString()} shows for a value. */
    Object describe(Object value) {
        return value;
    }

    private static boolean isEmptyList(Object value) {
        return value instanceof List && ((List<?>) value).isEmpty();
    }
}
