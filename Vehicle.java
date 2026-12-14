/**
 * Abstract base class representing a generic Vehicle.
 *
 * Demonstrates Key OOP Concepts:
 * 1. Abstraction: Defines common properties (number, owner) and declares abstract rate methods
 *    that every specific vehicle type must implement.
 * 2. Encapsulation: Fields are private and accessed via public getters.
 * 3. Polymorphism: Subclasses implement their own rates, allowing calculateFee() to compute
 *    the correct amount regardless of the actual vehicle subtype.
 */
public abstract class Vehicle {
    // Encapsulated state of a vehicle
    private String number;
    private String ownerName;

    /**
     * Constructs a vehicle with its registration number and owner name.
     * Normalizes the vehicle number to uppercase.
     */
    public Vehicle(String number, String ownerName) {
        this.number = number.toUpperCase();
        this.ownerName = ownerName;
    }

    // Getters for encapsulated fields
    public String getNumber()    { return number; }
    public String getOwnerName() { return ownerName; }

    /**
     * Abstract methods to be implemented by specific vehicle types:
     * - getType(): returns the category (e.g., "BIKE", "CAR", "TRUCK")
     * - getFirstHourRate(): initial charge for the first hour of parking
     * - getPerHourRate(): charge for each additional hour
     */
    public abstract String getType();
    public abstract int getFirstHourRate();
    public abstract int getPerHourRate();

    /**
     * Calculates the parking fee based on the number of billable hours.
     * Polymorphic behavior: calls the subclass implementation of getFirstHourRate()
     * and getPerHourRate().
     *
     * @param hours billable parking hours (minimum 1)
     * @return total fee in Rupees
     */
    public int calculateFee(int hours) {
        if (hours <= 1) return getFirstHourRate();
        return getFirstHourRate() + (hours - 1) * getPerHourRate();
    }

    /**
     * Factory method to reconstruct the appropriate Vehicle subclass from stored
     * database records (e.g., when loading active tickets from MySQL).
     *
     * @param type vehicle type string ("BIKE", "CAR", "TRUCK")
     * @param number vehicle registration number
     * @param ownerName owner's name
     * @return a concrete instance of Bike, Car, or Truck
     */
    public static Vehicle create(String type, String number, String ownerName) {
        if (type == null) return null;
        switch (type.trim().toUpperCase()) {
            case "BIKE": return new Bike(number, ownerName);
            case "CAR": return new Car(number, ownerName);
            case "TRUCK": return new Truck(number, ownerName);
            default: throw new IllegalArgumentException("Unknown vehicle type: " + type);
        }
    }

    @Override
    public String toString() {
        return getType() + " [" + number + ", owner: " + ownerName + "]";
    }
}
