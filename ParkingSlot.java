/**
 * Represents an individual parking slot within the parking facility.
 * Each slot has a designated floor, slot number, and vehicle type it accommodates.
 */
public class ParkingSlot {
    private int floor;          // Floor number (1-based index)
    private int number;         // Slot number on that floor (1-based index)
    private String slotType;    // Allowed vehicle type ("BIKE", "CAR", "TRUCK")
    private Vehicle vehicle;    // Current parked vehicle (null indicates slot is vacant)

    /**
     * Initializes a slot with floor location, slot number, and assigned vehicle type.
     */
    public ParkingSlot(int floor, int number, String slotType) {
        this.floor = floor;
        this.number = number;
        this.slotType = slotType;
    }

    // Accessors
    public int getFloor()          { return floor; }
    public int getNumber()         { return number; }
    public String getSlotType()    { return slotType; }
    public Vehicle getVehicle()    { return vehicle; }

    /**
     * Checks if the slot is currently free.
     * @return true if vacant, false if occupied
     */
    public boolean isEmpty() {
        return vehicle == null;
    }

    /**
     * Assigns a vehicle to this slot.
     */
    public void park(Vehicle v) {
        this.vehicle = v;
    }

    /**
     * Releases this slot, making it available for subsequent vehicles.
     */
    public void free() {
        this.vehicle = null;
    }

    /**
     * Formats the slot into a user-friendly unique identifier (e.g., "F1-S03" for Floor 1, Slot 3).
     */
    public String getId() {
        return String.format("F%d-S%02d", floor, number);
    }
}
