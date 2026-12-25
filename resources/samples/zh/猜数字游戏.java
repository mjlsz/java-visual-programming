import java.util.Random;
import java.util.Scanner;

/**
 * 猜数字游戏：演示标准输入与循环。
 * 运行后在下方的“标准输入”里输入数字并按回车。
 */
public class 猜数字游戏 {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        int answer = new Random().nextInt(100) + 1;
        int attempts = 0;
        System.out.println("我想好了一个 1 到 100 之间的数字，来猜猜看吧！");
        while (true) {
            System.out.print("请输入你猜的数字：");
            if (!scanner.hasNextInt()) {
                String line = scanner.nextLine();
                System.out.println("“" + line + "”不是数字，请输入 1 到 100 之间的整数。");
                continue;
            }
            int guess = scanner.nextInt();
            attempts++;
            if (guess < 1 || guess > 100) {
                System.out.println("请输入 1 到 100 之间的整数。");
            } else if (guess < answer) {
                System.out.println("小了一点，再试试。");
            } else if (guess > answer) {
                System.out.println("大了一点，再试试。");
            } else {
                System.out.println("猜对了！答案就是 " + answer + "，你一共猜了 " + attempts + " 次。");
                break;
            }
        }
    }
}
