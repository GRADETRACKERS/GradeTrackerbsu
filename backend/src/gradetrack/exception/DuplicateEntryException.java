package gradetrack.exception;

/** Something that already exists (a course, an activity type) was added again. */
public class DuplicateEntryException extends InvalidInputException {
    private String existing;

    public DuplicateEntryException(String message, String existing) {
        super(message);
        this.existing = existing;
    }

    public String getExisting() { return existing; }
}
