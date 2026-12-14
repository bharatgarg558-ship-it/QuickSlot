/**
 * Represents a four-wheeler Car.
 * Inherits from the abstract Vehicle class and defines specific parking rates.
 * Rates:
 * - Rs 40 for the 1st hour
 * - Rs 20 for each additional hour
 */
public class Car extends Vehicle {

    public Car(String number, String owner) {
        super(number, owner);
    }

    @Override
    public String getType() {
        return "CAR";
    }

    @Override
    public int getFirstHourRate() {
        return 40; // Base charge for first hour
    }

    @Override
    public int getPerHourRate() {
        return 20; // Incremental hourly rate
    }
}
