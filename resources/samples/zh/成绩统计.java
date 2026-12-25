import java.util.Arrays;

/**
 * 成绩统计：数组、排序与格式化输出示例。
 */
public class 成绩统计 {
    public static void main(String[] args) {
        int[] scores = {88, 95, 72, 90, 63, 100, 84};
        Arrays.sort(scores);
        int sum = 0;
        for (int score : scores) {
            sum += score;
        }
        System.out.println("成绩（从低到高）：" + Arrays.toString(scores));
        System.out.printf("平均分：%.1f%n", sum / (double) scores.length);
        System.out.println("最高分：" + scores[scores.length - 1]);
        System.out.println("最低分：" + scores[0]);
    }
}
