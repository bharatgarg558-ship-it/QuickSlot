/**
 * Represents a parking receipt / ticket issued when a vehicle enters the facility.
 * Serves as proof of parking and contains timing details needed to compute charges at exit.
 */
public class Ticket {
    // Static counter used to generate unique ticket numbers in memory
    private static int counter = 1000;

    private int ticketId;       // Unique ID of the ticket (primary key in MySQL)
    private Vehicle vehicle;    // Vehicle associated with this ticket
    private ParkingSlot slot;   // Slot allocated to this vehicle
    private int entryMinutes;   // Minutes since midnight (used for duration calculations)
    private String entryTime;   // Display string in 24-hr format (e.g., "09:30")

    /**
     * Constructor for newly issued tickets (in-memory generation).
     */
    public Ticket(Vehicle vehicle, ParkingSlot slot, int entryMinutes, String entryTime) {
        this.ticketId = ++counter;
        this.vehicle = vehicle;
        this.slot = slot;
        this.entryMinutes = entryMinutes;
        this.entryTime = entryTime;
    }

    /**
     * Overloaded constructor used when loading existing tickets from the MySQL database.
     * Ensures ticket ID from DB is preserved and static counter is kept higher than any loaded ID.
     */
    public Ticket(int ticketId, Vehicle vehicle, ParkingSlot slot, int entryMinutes, String entryTime) {
        this.ticketId = ticketId;
        this.vehicle = vehicle;
        this.slot = slot;
        this.entryMinutes = entryMinutes;
        this.entryTime = entryTime;
        if (ticketId > counter) {
            counter = ticketId;
        }
    }

    /**
     * Synchronizes the static ticket counter so newly issued tickets
     * always have unique IDs higher than existing database records.
     */
    public static void setCounterIfGreater(int val) {
        if (val > counter) {
            counter = val;
        }
    }

    // Accessors
    public int getTicketId()       { return ticketId; }
    public Vehicle getVehicle()    { return vehicle; }
    public ParkingSlot getSlot()   { return slot; }
    public int getEntryMinutes()   { return entryMinutes; }
    public String getEntryTime()   { return entryTime; }
}
