package gradetrack.exception;

/** Input that the system cannot accept. The message is shown to the user as-is. */
public class InvalidInputException extends Exception {
    public InvalidInputException(String message) { super(message); }
}
