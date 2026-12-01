package gradetrack.logic;

import gradetrack.exception.InvalidInputException;
import gradetrack.exception.TargetTooLowException;
import gradetrack.model.Course;

/** All grade calculations. */
public class GradeCalculator {

    /** The running grade of a course. */
    public static class Stats {
        public double gradedWeight;   // weight of the categories that already have scores
        public double totalWeight;    // weight of all categories
        public double earned;         // total of the category grades (by weight) out of totalWeight
        public Double grade;          // INITIAL grade: total score per component over the graded part, null when nothing is graded
        public Double finalGrade;     // FINAL grade = initial x 0.625 + 37.5, null when nothing is graded

        /** How much of the course is already graded. */
        public double gradedPercent() { return totalWeight > 0 ? gradedWeight / totalWeight * 100 : 0; }
    }

    public static Stats stats(Course c) {
        Stats s = new Stats();
        for (String category : c.categories()) {
            double weight = c.getWeight(category);
            double[] t = c.totals(category);   // t[0] = score, t[1] = total possible
            s.totalWeight += weight;
            if (t[1] > 0) {
                s.gradedWeight += weight;
                s.earned += GradeScale.categoryGrade(t[0], t[1]) / 100 * weight;   // category grade, by weight
            }
        }
        if (s.gradedWeight > 0) {
            s.grade = s.earned / s.gradedWeight * 100;
            s.finalGrade = GradeScale.finalGrade(s.grade);
        }
        return s;
    }

    /** The four possible answers to "what do I need on the rest of the course?". */
    public enum Kind { ALL_GRADED, SECURED, IMPOSSIBLE, NEEDED }

    public static class TargetResult {
        public Kind kind;
        public double needed;         // average % needed on the ungraded work
        public double earned;         // initial-grade points earned so far
        public double totalWeight;
        public double ungraded;       // % of the course still ungraded
        public double bestPossible;   // FINAL grade if every remaining item is perfect (or the final grade when all is graded)
    }

    /** Throws TargetTooLowException below the passing mark, and InvalidInputException for any other unusable target. */
    public static TargetResult target(Course c, double target) throws InvalidInputException {
        if (Double.isNaN(target)) { throw new InvalidInputException("Enter a target grade to see what you need."); }
        if (target < GradeScale.PASSING_MARK) { throw new TargetTooLowException(GradeScale.PASSING_MARK); }
        if (target > 100) { throw new InvalidInputException("Target grade can\u2019t be more than 100."); }
        Stats s = stats(c);
        if (s.totalWeight <= 0) { throw new InvalidInputException("Set the category weights for this course first."); }

        TargetResult r = new TargetResult();
        r.earned = s.earned;
        r.totalWeight = s.totalWeight;
        double remaining = s.totalWeight - s.gradedWeight;
        if (remaining <= 0) {
            r.kind = Kind.ALL_GRADED;
            r.bestPossible = GradeScale.finalGrade(s.earned / s.totalWeight * 100);
            return r;
        }
        r.ungraded = remaining / s.totalWeight * 100;
        r.bestPossible = GradeScale.finalGrade((s.earned + remaining) / s.totalWeight * 100);
        // The target is a FINAL grade: turn it back into the initial grade, then into the category grade the rest
        // of the course must reach, then into the percent of the perfect score that gives that category grade
        double categoryGradeNeeded = (GradeScale.initialFor(target) / 100 * s.totalWeight - s.earned) / remaining * 100;
        r.needed = GradeScale.percentFor(categoryGradeNeeded);
        r.kind = r.needed <= 0 ? Kind.SECURED : r.needed > 100 ? Kind.IMPOSSIBLE : Kind.NEEDED;
        return r;
    }
}
