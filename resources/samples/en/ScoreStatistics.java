import java.util.Arrays;

/**
 * Score statistics: arrays, sorting and formatted output.
 */
public class ScoreStatistics {
    public static void main(String[] args) {
        int[] scores = {88, 95, 72, 90, 63, 100, 84};
        Arrays.sort(scores);
        int sum = 0;
        for (int score : scores) {
            sum += score;
        }
        System.out.println("Scores (low to high): " + Arrays.toString(scores));
        System.out.printf("Average: %.1f%n", sum / (double) scores.length);
        System.out.println("Highest: " + scores[scores.length - 1]);
        System.out.println("Lowest: " + scores[0]);
    }
}
