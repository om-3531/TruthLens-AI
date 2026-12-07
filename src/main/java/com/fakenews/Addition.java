public class Addition {
    
    // Method to add two numbers
    public static int add(int a, int b) {
        return a + b;
    }
    
    // Method to add three numbers
    public static int add(int a, int b, int c) {
        return a + b + c;
    }
    
    // Method to add two double numbers
    public static double add(double a, double b) {
        return a + b;
    }
    
    // Main method to demonstrate the addition
    public static void main(String[] args) {
        // Adding two integers
        int result1 = add(10, 20);
        System.out.println("Addition of 10 and 20: " + result1);
        
        // Adding three integers
        int result2 = add(5, 10, 15);
        System.out.println("Addition of 5, 10, and 15: " + result2);
        
        // Adding two double numbers
        double result3 = add(10.5, 20.3);
        System.out.println("Addition of 10.5 and 20.3: " + result3);
    }
}
