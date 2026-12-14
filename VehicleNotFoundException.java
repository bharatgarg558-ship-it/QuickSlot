/**
 * Custom checked exception thrown when an exit or lookup operation is attempted
 * for a vehicle registration number that is not currently parked in the system.
 */
public class VehicleNotFoundException extends Exception {
    public VehicleNotFoundException(String msg) {
        super(msg);
    }
}
