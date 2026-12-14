/**
 * Represents a heavy vehicle (Truck / Bus).
 * Inherits from the abstract Vehicle class and defines specific parking rates.
 * Rates:
 * - Rs 80 for the 1st hour
 * - Rs 40 for each additional hour
 */
public class Truck extends Vehicle {

    public Truck(String number, String owner) {
        super(number, owner);
    }

    @Override
    public String getType() {
        return "TRUCK";
    }

    @Override
    public int getFirstHourRate() {
        return 80; // Base charge for first hour
    }

    @Override
    public int getPerHourRate() {
        return 40; // Incremental hourly rate
    }
}
