/**
 * Represents a two-wheeler Bike.
 * Inherits from the abstract Vehicle class and defines specific parking rates.
 * Rates:
 * - Rs 20 for the 1st hour
 * - Rs 10 for each additional hour
 */
public class Bike extends Vehicle {

    public Bike(String number, String owner) {
        super(number, owner);
    }

    @Override
    public String getType() {
        return "BIKE";
    }

    @Override
    public int getFirstHourRate() {
        return 20; // Base charge for first hour
    }

    @Override
    public int getPerHourRate() {
        return 10; // Incremental hourly rate
    }
}
