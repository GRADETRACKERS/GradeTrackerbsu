package gradetrack.service;

import gradetrack.exception.DuplicateEntryException;
import gradetrack.exception.InvalidInputException;
import gradetrack.exception.NotFoundException;
import gradetrack.logic.GradeCalculator;
import gradetrack.logic.GradeScale;
import gradetrack.logic.TextUtil;
import gradetrack.logic.Validator;
import gradetrack.model.Assessment;
import gradetrack.model.Course;
import gradetrack.model.GradeBook;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The application layer. The web server only turns HTTP into calls on this class; every rule
 * (validation, calculation, searching, sorting, saving) lives here or in the model/logic packages.
 * Every method returns plain Maps and Lists, ready to be written as JSON.
 */
public class GradeService {
    private GradeBook book;

    public GradeService(GradeBook book) { this.book = book; }

    /** Builds a Map from key, value, key, value, ... (the order is kept). */
    public static Map<String, Object> map(Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) { m.put((String) pairs[i], pairs[i + 1]); }
        return m;
    }

    // ------------------------------------------------------------------ reading

    /** All courses (searched and sorted when asked), each with its computed grade. */
    public Map<String, Object> state(String keyword, String sort) {
        String mode = "name".equals(sort) ? GradeBook.SORT_NAME : "grade".equals(sort) ? GradeBook.SORT_GRADE : GradeBook.SORT_ADDED;
        List<Object> list = new ArrayList<>();
        for (Course c : book.search(keyword, mode)) { list.add(courseMap(c)); }
        return map("courses", list);
    }

    /** The scores of one course, searched by name or type and sorted. */
    public Map<String, Object> items(String courseId, String keyword, String sort) throws NotFoundException {
        List<Object> list = new ArrayList<>();
        for (Assessment a : course(courseId).searchItems(keyword, sort)) { list.add(itemMap(a)); }
        return map("items", list);
    }

    /** Is the typed activity type already in the list (ignoring capitals and small typos)? */
    public Map<String, Object> typeCheck(String courseId, String type) throws NotFoundException {
        return map("similar", TextUtil.findSimilar(type, course(courseId).categories()));
    }

    /** What average is needed on the remaining work to reach the target? */
    public Map<String, Object> target(String courseId, String targetText) throws NotFoundException, InvalidInputException {
        Course c = course(courseId);
        double target = Validator.numberOrNaN(targetText);
        GradeCalculator.TargetResult r = GradeCalculator.target(c, target);   // may throw TargetTooLowException
        return map("kind", r.kind.name(), "target", target, "needed", r.needed, "earned", r.earned,
                "totalWeight", r.totalWeight, "ungraded", r.ungraded, "bestPossible", r.bestPossible);
    }

    /** The GPA weighted by credits, with one row per course. */
    public Map<String, Object> gpa() {
        List<Object> rows = new ArrayList<>();
        for (Course c : book.getCourses()) {
            GradeCalculator.Stats s = GradeCalculator.stats(c);
            boolean graded = s.finalGrade != null;
            rows.add(map("name", c.getName(), "credits", c.getCredits(), "initial", s.grade, "percent", s.finalGrade,
                    "points", graded ? GradeScale.points(s.finalGrade) : null,
                    "description", graded ? GradeScale.describe(s.finalGrade) : null));
        }
        // gpa is snapped to the scale (1.98 -> 2.00); average is the credit-weighted value before snapping (NaN is written as null)
        return map("gpa", GradeScale.gpa(book.getCourses()), "average", GradeScale.weightedAverage(book.getCourses()), "rows", rows);
    }

    // ------------------------------------------------------------------ changing

    public Map<String, Object> addCourse(String name, Object credits) throws InvalidInputException, IOException {
        if (name == null || name.trim().isEmpty()) { throw new InvalidInputException("Enter a subject name."); }
        Course c = new Course(name, Validator.requireNumber(Validator.asText(credits), "Credits must be 0 or more."));
        book.addCourse(c);                       // throws DuplicateEntryException
        Map<String, Object> out = saved();
        out.put("created", c.getId());
        return out;
    }

    public Map<String, Object> deleteCourse(String courseId) throws NotFoundException, IOException {
        book.removeCourse(course(courseId));
        return saved();
    }

    /** Adds a score. When custom is true the type was typed by the student, so it is checked against the existing types first. */
    public Map<String, Object> addItem(String courseId, String type, boolean custom, String name, Object score, Object max)
            throws NotFoundException, InvalidInputException, IOException {
        Course c = course(courseId);
        String category = type;
        if (custom) {
            String existing = TextUtil.findSimilar(type, c.categories());
            if (existing != null) {
                throw new DuplicateEntryException("\u201c" + existing
                        + "\u201d is already in the list. Choose it from the Type dropdown instead.", existing);
            }
            category = TextUtil.clean(type);
        }
        // a bad number becomes NaN, and the model's own setters reject it with the message
        c.addAssessment(category, name, readScore(score), Validator.numberOrNaN(Validator.asText(max)));
        return saved();
    }

    public Map<String, Object> setScore(String courseId, String itemId, Object score)
            throws NotFoundException, InvalidInputException, IOException {
        item(course(courseId), itemId).setScore(readScore(score));
        return saved();
    }

    public Map<String, Object> deleteItem(String courseId, String itemId) throws NotFoundException, IOException {
        Course c = course(courseId);
        c.removeAssessment(item(c, itemId));
        return saved();
    }

    public Map<String, Object> setWeight(String courseId, String category, Object weight)
            throws NotFoundException, InvalidInputException, IOException {
        Course c = course(courseId);
        String match = null;
        for (String cat : c.categories()) {
            if (cat.equalsIgnoreCase(category)) { match = cat; }
        }
        if (match == null) { throw new NotFoundException("This course has no category called \u201c" + category + "\u201d."); }
        c.setWeight(match, Validator.requireNumber(Validator.asText(weight), "Weight must be 0 or more."));
        return saved();
    }

    // ------------------------------------------------------------------ helpers

    /** Saves after a change, then gives the updated courses back. */
    private Map<String, Object> saved() throws IOException {
        book.save();
        return state(null, null);
    }

    /** Blank means "not graded yet" (null). Text that is not a number becomes NaN, which the model rejects. */
    private Double readScore(Object value) {
        String text = Validator.asText(value);
        return text.trim().isEmpty() ? null : Validator.numberOrNaN(text);
    }

    private Course course(String id) throws NotFoundException {
        Course c = book.findById(id);
        if (c == null) { throw new NotFoundException("That course no longer exists."); }
        return c;
    }

    private Assessment item(Course c, String id) throws NotFoundException {
        Assessment a = c.findItem(id);
        if (a == null) { throw new NotFoundException("That score no longer exists."); }
        return a;
    }

    private Map<String, Object> courseMap(Course c) {
        Map<String, Object> weights = new LinkedHashMap<>();
        Map<String, Object> totals = new LinkedHashMap<>();
        for (String cat : c.categories()) {
            double[] t = c.totals(cat);
            weights.put(cat, c.getWeight(cat));
            totals.put(cat, map("score", t[0], "max", t[1]));
        }
        GradeCalculator.Stats s = GradeCalculator.stats(c);
        List<Object> itemList = new ArrayList<>();
        for (Assessment a : c.getItems()) { itemList.add(itemMap(a)); }
        return map("id", c.getId(), "name", c.getName(), "credits", c.getCredits(),
                "categories", c.categories(), "weights", weights, "totals", totals,
                "stats", map("gw", s.gradedWeight, "tw", s.totalWeight, "earned", s.earned,
                        "grade", s.grade, "final", s.finalGrade, "graded", s.gradedPercent()),
                "items", itemList);
    }

    private Map<String, Object> itemMap(Assessment a) {
        // POLYMORPHISM: each subclass reports its own category
        return map("id", a.getId(), "name", a.getName(), "type", a.getCategory(),
                "score", a.getScore(), "max", a.getMax(), "percent", a.isGraded() ? a.getPercent() : null);
    }
}
