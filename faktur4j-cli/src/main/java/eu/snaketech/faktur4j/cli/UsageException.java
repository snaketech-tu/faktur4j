package eu.snaketech.faktur4j.cli;

/** Thrown when the tool is called with arguments it does not understand. */
final class UsageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    UsageException(String message) {
        super(message);
    }
}
