import java.util.Scanner;

public class hello {
    
    // Method to greet the user
    public static void greetUser(String name) {
        System.out.println("Welcome, " + name + "!");
    }
    
    // Method to calculate factorial
    public static int factorial(int n) {
        if (n <= 1) {
            return 1;
        }
        return n * factorial(n - 1);
    }
    
    // Method to check if a number is prime
    public static boolean isPrime(int num) {
        if (num <= 1) {
            return false;
        }
        for (int i = 2; i <= Math.sqrt(num); i++) {
            if (num % i == 0) {
                return false;
            }
        }
        return true;
    }
    
    // Main method
    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        
        // Get user name
        System.out.print("Enter your name: ");
        String name = sc.nextLine();
        greetUser(name);
        
        // Calculate factorial
        System.out.print("Enter a number to find its factorial: ");
        int num = sc.nextInt();
        System.out.println("Factorial of " + num + " is: " + factorial(num));
        
        // Check if a number is prime
        System.out.print("Enter a number to check if it's prime: ");
        int checkNum = sc.nextInt();
        if (isPrime(checkNum)) {
            System.out.println(checkNum + " is a prime number.");
        } else {
            System.out.println(checkNum + " is not a prime number.");
        }
        
        sc.close();
    }
}
