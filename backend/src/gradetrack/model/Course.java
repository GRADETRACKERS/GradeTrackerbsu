package gradetrack.model;

import gradetrack.exception.InvalidInputException;
import gradetrack.logic.TextUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A subject: its credits, the weight of each category and all of its assessments. */
public class Course {
    private static final String[] BUILT_IN = {"Quiz", "Test", "Examination", "Laboratory"};   // STATIC member
    private static final double[] DEFAULT_WEIGHT = {20, 30, 50, 0};
    private static int nextId = 1;                                                           // STATIC member

    private String id;
    private String name;
    private double credits;
    private Map<String, Double> weights = new LinkedHashMap<>();   // category -> percent
    private List<Assessment> items = new ArrayList<>();

    public Course(String name, double credits) throws InvalidInputException {
        this.id = "c" + nextId++;
        setName(name);
        setCredits(credits);
        for (int i = 0; i < BUILT_IN.length; i++) { weights.put(BUILT_IN[i], DEFAULT_WEIGHT[i]); }
    }

    /** CONSTRUCTOR OVERLOADING: credits default to 3. */
    public Course(String name) throws InvalidInputException { this(name, 3); }

    public String getId() { return id; }
    public String getName() { return name; }
    public double getCredits() { return credits; }
    public List<Assessment> getItems() { return new ArrayList<>(items); }            // a copy, so the real list is safe
    public Map<String, Double> getWeights() { return new LinkedHashMap<>(weights); }

    public double getWeight(String category) {
        Double w = weights.get(category);
        return w == null ? 0 : w;
    }

    public void setName(String name) throws InvalidInputException {
        if (name == null || name.trim().isEmpty()) { throw new InvalidInputException("Enter a subject name."); }
        this.name = name.trim();
    }

    public void setCredits(double credits) throws InvalidInputException {
        if (Double.isNaN(credits) || credits < 0) { throw new InvalidInputException("Credits must be 0 or more."); }
        this.credits = credits;
    }

    public void setWeight(String category, double weight) throws InvalidInputException {
        if (Double.isNaN(weight) || weight < 0) { throw new InvalidInputException("Weight must be 0 or more."); }
        weights.put(category, weight);
    }

    /** METHOD OVERLOADING (1 of 2): add an object that was already built. */
    public void addAssessment(Assessment a) {
        items.add(a);
        weights.putIfAbsent(a.getCategory(), 0.0);   // a new custom type starts at 0%
    }

    /** METHOD OVERLOADING (2 of 2): build the right kind of assessment from raw values. */
    public void addAssessment(String category, String name, Double score, double max) throws InvalidInputException {
        addAssessment(Assessment.create(category, name, score, max));
    }

    public void removeAssessment(Assessment a) { items.remove(a); }

    public Assessment findItem(String itemId) {
        for (Assessment a : items) {
            if (a.getId().equals(itemId)) { return a; }
        }
        return null;
    }

    /** SEARCH the scores by name or type, then SORT them by "name", "type" or "score" (best first). */
    public List<Assessment> searchItems(String keyword, String sortMode) {
        String k = TextUtil.keyword(keyword);
        List<Assessment> out = new ArrayList<>();
        for (Assessment a : items) {
            if (a.getName().toLowerCase().contains(k) || a.getCategory().toLowerCase().contains(k)) { out.add(a); }
        }
        TextUtil.bubbleSort(out, (a, b) -> mustSwap(a, b, sortMode));   // any other mode never swaps: order added stays
        return out;
    }

    /** True when a must go after b. */
    private boolean mustSwap(Assessment a, Assessment b, String sortMode) {
        if ("name".equals(sortMode)) { return a.getName().compareToIgnoreCase(b.getName()) > 0; }
        if ("type".equals(sortMode)) { return a.getCategory().compareToIgnoreCase(b.getCategory()) > 0; }
        if ("score".equals(sortMode)) {
            if (!a.isGraded()) { return b.isGraded(); }            // not graded yet goes last
            return b.isGraded() && b.getPercent() > a.getPercent();
        }
        return false;
    }

    /** The built-in categories first, then every custom category used by this course. */
    public List<String> categories() {
        List<String> out = new ArrayList<>(Arrays.asList(BUILT_IN));
        for (Assessment a : items) {
            boolean found = false;
            for (String c : out) { found = found || c.equalsIgnoreCase(a.getCategory()); }
            if (!found) { out.add(a.getCategory()); }
        }
        return out;
    }

    /** Total score and total possible points of the graded work in one category: {score, max}. */
    public double[] totals(String category) {
        double score = 0;
        double max = 0;
        for (Assessment a : items) {
            if (a.getCategory().equalsIgnoreCase(category) && a.isGraded()) {
                score += a.getScore();
                max += a.getMax();
            }
        }
        return new double[] {score, max};
    }
}
