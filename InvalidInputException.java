/**
 * Custom checked exception thrown when user input violates validation rules
 * (e.g., malformed vehicle number, invalid time string, empty owner name).
 */
public class InvalidInputException extends Exception {
    public InvalidInputException(String msg) {
        super(msg);
    }
}
