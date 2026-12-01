package gradetrack.model;

import gradetrack.exception.InvalidInputException;

/** INHERITANCE: a built-in kind of assessment. */
public class Laboratory extends Assessment {
    public Laboratory(String name, Double score, double max) throws InvalidInputException { super(name, score, max); }
    @Override public String getCategory() { return "Laboratory"; }
}
