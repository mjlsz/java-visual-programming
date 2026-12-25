import java.util.Random;
import java.util.Scanner;

/**
 * Guess the number: demonstrates standard input and loops.
 * After running, type a number in "Standard input" below and press Enter.
 */
public class GuessNumber {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        int answer = new Random().nextInt(100) + 1;
        int attempts = 0;
        System.out.println("I picked a number between 1 and 100. Can you guess it?");
        while (true) {
            System.out.print("Enter your guess: ");
            if (!scanner.hasNextInt()) {
                String line = scanner.nextLine();
                System.out.println("\"" + line + "\" is not a number. Enter an integer from 1 to 100.");
                continue;
            }
            int guess = scanner.nextInt();
            attempts++;
            if (guess < 1 || guess > 100) {
                System.out.println("Enter an integer from 1 to 100.");
            } else if (guess < answer) {
                System.out.println("Too low. Try again.");
            } else if (guess > answer) {
                System.out.println("Too high. Try again.");
            } else {
                System.out.println("Correct! The answer is " + answer + ". You guessed it in " + attempts + " attempt(s).");
                break;
            }
        }
    }
}
