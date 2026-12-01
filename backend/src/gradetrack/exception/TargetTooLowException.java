package gradetrack.exception;

/** The target final grade is below the passing mark. */
public class TargetTooLowException extends InvalidInputException {
    public TargetTooLowException(int minimum) { super("Target grade must be at least " + minimum + " (the passing mark)."); }
}
