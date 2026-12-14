/**
 * Custom checked exception thrown when a vehicle attempts to park
 * but all slots for its specific vehicle type are already occupied.
 */
public class ParkingFullException extends Exception {
    public ParkingFullException(String msg) {
        super(msg);
    }
}
