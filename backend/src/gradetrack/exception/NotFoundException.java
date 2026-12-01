package gradetrack.exception;

/** A course, a score or a web address that was asked for does not exist. */
public class NotFoundException extends Exception {
    public NotFoundException(String message) { super(message); }
}
