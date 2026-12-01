package gradetrack.model;

import gradetrack.exception.InvalidInputException;
import gradetrack.logic.GradeScale;

/**
 * ABSTRACTION: one graded piece of work (quiz, test, ...). Each subclass only decides its category name.
 * ENCAPSULATION: private fields that change only through validated setters.
 */
public abstract class Assessment {
    private static int nextId = 1;   // STATIC: one counter shared by all objects

    private String id;
    private String name;
    private Double score;            // null = not graded yet
    private double max;

    protected Assessment(String name, Double score, double max) throws InvalidInputException {
        this.id = "a" + nextId++;
        setName(name);
        setMax(max);                 // max first, because setScore compares with it
        setScore(score);
    }

    /** POLYMORPHISM: each subclass answers with its own category. */
    public abstract String getCategory();

    public String getId() { return id; }
    public String getName() { return name; }
    public double getMax() { return max; }
    public Double getScore() { return score; }
    public boolean isGraded() { return score != null; }

    /** Percent of this score: (score / perfect score) x 62.5 + 37.5 (0 when not graded). */
    public double getPercent() { return score == null ? 0 : GradeScale.categoryGrade(score, max); }

    public void setName(String name) throws InvalidInputException {
        if (name == null || name.trim().isEmpty()) { throw new InvalidInputException("Name this score, for example \u201cQuiz 2\u201d."); }
        this.name = name.trim();
    }

    public void setMax(double max) throws InvalidInputException {
        if (Double.isNaN(max) || max <= 0) { throw new InvalidInputException("\u201cOut of\u201d must be greater than 0."); }
        this.max = max;
    }

    public void setScore(Double score) throws InvalidInputException {
        if (score != null && (score.isNaN() || score < 0)) { throw new InvalidInputException("Score must be 0 or more, or blank if not graded yet."); }
        if (score != null && score > max) { throw new InvalidInputException("Score can\u2019t be higher than the total."); }
        this.score = score;
    }

    /** Picks the right subclass from the category text. Any other category becomes a CustomActivity. */
    public static Assessment create(String category, String name, Double score, double max) throws InvalidInputException {
        if (category == null || category.trim().isEmpty()) { throw new InvalidInputException("Type in the kind of activity, for example \u201cProject\u201d."); }
        String c = category.trim();
        if (c.equalsIgnoreCase("Quiz")) { return new Quiz(name, score, max); }
        if (c.equalsIgnoreCase("Test")) { return new Test(name, score, max); }
        if (c.equalsIgnoreCase("Examination")) { return new Examination(name, score, max); }
        if (c.equalsIgnoreCase("Laboratory")) { return new Laboratory(name, score, max); }
        return new CustomActivity(c, name, score, max);
    }
}
