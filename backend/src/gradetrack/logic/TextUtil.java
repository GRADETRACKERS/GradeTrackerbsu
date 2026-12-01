package gradetrack.logic;

import java.util.List;
import java.util.function.BiPredicate;

/** Text helpers, the shared bubble sort, and the "is this activity type already there?" check that forgives small typos. */
public class TextUtil {

    /** Trim and collapse repeated spaces. */
    public static String clean(String raw) { return raw == null ? "" : raw.replaceAll("\\s+", " ").trim(); }

    /** A search keyword in lower case (blank when there is none). */
    public static String keyword(String raw) { return raw == null ? "" : raw.trim().toLowerCase(); }

    /** BUBBLE SORT: swap neighbours that are in the wrong order. mustSwap(a, b) is true when a must go after b. */
    public static <T> void bubbleSort(List<T> list, BiPredicate<T, T> mustSwap) {
        for (int i = 0; i < list.size() - 1; i++) {
            for (int j = 0; j < list.size() - 1 - i; j++) {
                if (mustSwap.test(list.get(j), list.get(j + 1))) {
                    T temp = list.get(j);
                    list.set(j, list.get(j + 1));
                    list.set(j + 1, temp);
                }
            }
        }
    }

    /** Edit distance: the number of single-letter changes between two words. */
    public static int distance(String a, String b) {
        int[][] table = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) { table[i][0] = i; }
        for (int j = 0; j <= b.length(); j++) { table[0][j] = j; }
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int best = Math.min(table[i - 1][j] + 1, table[i][j - 1] + 1);   // delete or insert a letter
                table[i][j] = Math.min(best, table[i - 1][j - 1] + cost);        // or replace a letter
            }
        }
        return table[a.length()][b.length()];
    }

    /** Returns the existing name that the typed text matches (capitals and small typos allowed), or null if it is new. */
    public static String findSimilar(String raw, List<String> existing) {
        String typed = clean(raw).toLowerCase();
        if (typed.isEmpty()) { return null; }
        for (String name : existing) {
            String lower = name.toLowerCase();
            int allowed = lower.length() >= 7 ? 2 : lower.length() >= 4 ? 1 : 0;   // longer words allow more typos
            if (distance(lower, typed) <= allowed) { return name; }
        }
        return null;
    }
}
