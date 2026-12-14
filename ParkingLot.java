import java.sql.SQLException;
import java.util.*;

/**
 * ParkingLot manages the parking facility and strictly persists all actions to MySQL.
 */
public class ParkingLot {

    // 2D grid of parking slots: slots[floorIndex][slotIndex]
    private ParkingSlot[][] slots;

    // Fast O(1) lookup table: Vehicle Number -> Active Ticket
    private final HashMap<String, Ticket> activeTickets = new HashMap<>();

    // Chronological log of all completed parking receipts from MySQL
    private final ArrayList<String> history = new ArrayList<>();

    // Running tally of total parking revenue collected from MySQL
    private int totalEarnings = 0;

    // DAO layer for MySQL persistence
    private final ParkingDAO dao = new ParkingDAO();

    // MySQL connection status
    private boolean dbConnected = false;

    /**
     * Constructs a parking lot layout and synchronizes with MySQL.
     */
    public ParkingLot(int floors, int bikeSlots, int carSlots, int truckSlots) throws SQLException {
        int perFloor = bikeSlots + carSlots + truckSlots;
        slots = new ParkingSlot[floors][perFloor];

        for (int f = 0; f < floors; f++) {
            for (int s = 0; s < perFloor; s++) {
                String type;
                if (s < bikeSlots) {
                    type = "BIKE";
                } else if (s < bikeSlots + carSlots) {
                    type = "CAR";
                } else {
                    type = "TRUCK";
                }
                slots[f][s] = new ParkingSlot(f + 1, s + 1, type);
            }
        }

        // Initialize and synchronize state directly with MySQL
        initDatabase();
    }

    /**
     * Connects to MySQL, auto-creates database & tables, and restores active state.
     * Throws SQLException if connection fails so the application never operates on fake memory.
     */
    private void initDatabase() throws SQLException {
        dao.initializeDatabase(slots);
        dao.loadActiveTickets(slots, activeTickets);
        totalEarnings = dao.loadHistory(history);
        dbConnected = true;
        System.out.println("[DB] Connected to MySQL successfully! Database 'parking_system' verified.");
    }

    public boolean isDbConnected() {
        return dbConnected;
    }

    // ---------------- PARK VEHICLE ----------------

    /**
     * Parks a vehicle and saves it directly to MySQL.
     */
    public Ticket parkVehicle(Vehicle v, String entryTime)
            throws ParkingFullException, InvalidInputException {

        if (!dbConnected) {
            throw new InvalidInputException("Cannot park: MySQL database is disconnected.");
        }

        if (activeTickets.containsKey(v.getNumber())) {
            throw new InvalidInputException("Vehicle " + v.getNumber() + " is already parked!");
        }

        int entryMin = TimeUtil.toMinutes(entryTime);
        ParkingSlot slot = findFreeSlot(v.getType());

        int ticketId;
        try {
            ticketId = dao.parkVehicle(v, slot, entryTime.trim(), entryMin);
        } catch (SQLException e) {
            throw new InvalidInputException("Database error while parking vehicle: " + e.getMessage());
        }

        slot.park(v);
        Ticket t = new Ticket(ticketId, v, slot, entryMin, entryTime.trim());
        activeTickets.put(v.getNumber(), t);
        return t;
    }

    private ParkingSlot findFreeSlot(String type) throws ParkingFullException {
        for (ParkingSlot[] floor : slots) {
            for (ParkingSlot s : floor) {
                if (s.getSlotType().equals(type) && s.isEmpty()) return s;
            }
        }
        throw new ParkingFullException("Sorry! No empty " + type + " slot available.");
    }

    // ---------------- EXIT VEHICLE ----------------

    /**
     * Processes vehicle exit and persists the completion to MySQL.
     */
    public String exitVehicle(String number, String exitTime)
            throws VehicleNotFoundException, InvalidInputException {

        if (!dbConnected) {
            throw new InvalidInputException("Cannot exit: MySQL database is disconnected.");
        }

        number = number.replace(" ", "").toUpperCase();
        Ticket t = activeTickets.get(number);
        if (t == null) {
            throw new VehicleNotFoundException("No parked vehicle with number " + number);
        }

        int exitMin = TimeUtil.toMinutes(exitTime);
        int minutes = TimeUtil.duration(t.getEntryMinutes(), exitMin);
        int hours = TimeUtil.chargeableHours(minutes);
        Vehicle v = t.getVehicle();
        int fee = v.calculateFee(hours);

        // Update database in MySQL
        try {
            dao.exitVehicle(t.getTicketId(), t.getSlot().getId(), exitTime.trim(), minutes, hours, fee);
        } catch (SQLException e) {
            throw new InvalidInputException("Database error recording exit: " + e.getMessage());
        }

        // Update in-memory state
        t.getSlot().free();
        activeTickets.remove(number);
        totalEarnings += fee;

        // Build formatted receipt string
        StringBuilder sb = new StringBuilder();
        sb.append("\n========== PARKING RECEIPT ==========\n");
        sb.append(String.format("Ticket No   : %d%n", t.getTicketId()));
        sb.append(String.format("Vehicle     : %s (%s)%n", v.getNumber(), v.getType()));
        sb.append(String.format("Owner       : %s%n", v.getOwnerName()));
        sb.append(String.format("Slot        : %s%n", t.getSlot().getId()));
        sb.append(String.format("Entry Time  : %s%n", t.getEntryTime()));
        sb.append(String.format("Exit Time   : %s%n", exitTime.trim()));
        sb.append(String.format("Duration    : %s%n", TimeUtil.format(minutes)));
        sb.append(String.format("Charged For : %d hour(s)%n", hours));
        sb.append(String.format("Rate        : Rs %d first hour, Rs %d per extra hour%n",
                v.getFirstHourRate(), v.getPerHourRate()));
        sb.append("-------------------------------------\n");
        sb.append(String.format("TOTAL FEE   : Rs %d%n", fee));
        sb.append("=====================================\n");

        history.add(String.format("#%d  %-12s %-6s %s -> %s  %2d hr  Rs %d",
                t.getTicketId(), v.getNumber(), v.getType(),
                t.getEntryTime(), exitTime.trim(), hours, fee));
        return sb.toString();
    }

    // ---------------- DISPLAY & SEARCH ----------------

    public void showAvailability() {
        System.out.println("\n[ ] = empty   [X] = occupied   (B = Bike, C = Car, T = Truck)");
        for (int f = 0; f < slots.length; f++) {
            System.out.print("Floor " + (f + 1) + ":  ");
            for (ParkingSlot s : slots[f]) {
                char typeChar = s.getSlotType().charAt(0);
                System.out.print(typeChar + (s.isEmpty() ? "[ ] " : "[X] "));
            }
            System.out.println();
        }
        System.out.println("\nFree slots -> Bike: " + countFree("BIKE")
                + " | Car: " + countFree("CAR")
                + " | Truck: " + countFree("TRUCK"));
    }

    public int countFree(String type) {
        int count = 0;
        for (ParkingSlot[] floor : slots)
            for (ParkingSlot s : floor)
                if (s.getSlotType().equals(type) && s.isEmpty()) count++;
        return count;
    }

    public void findVehicle(String number) throws VehicleNotFoundException {
        number = number.replace(" ", "").toUpperCase();
        Ticket t = activeTickets.get(number);
        if (t == null) throw new VehicleNotFoundException("Vehicle " + number + " is not in the parking.");
        System.out.println(t.getVehicle() + " is at slot " + t.getSlot().getId()
                + " since " + t.getEntryTime() + " (Ticket #" + t.getTicketId() + ")");
    }

    public void listParked() {
        if (activeTickets.isEmpty()) {
            System.out.println("Parking is empty.");
            return;
        }
        List<Ticket> list = new ArrayList<>(activeTickets.values());
        list.sort(new Comparator<Ticket>() {
            @Override
            public int compare(Ticket t1, Ticket t2) {
                int cmp = t1.getVehicle().getType().compareTo(t2.getVehicle().getType());
                if (cmp != 0) return cmp;
                return t1.getSlot().getId().compareTo(t2.getSlot().getId());
            }
        });

        System.out.printf("%-8s %-12s %-6s %-15s %s%n", "Ticket", "Number", "Type", "Owner", "Slot / Entry");
        for (Ticket t : list) {
            Vehicle v = t.getVehicle();
            System.out.printf("%-8d %-12s %-6s %-15s %s @ %s%n", t.getTicketId(), v.getNumber(),
                    v.getType(), v.getOwnerName(), t.getSlot().getId(), t.getEntryTime());
        }
    }

    /**
     * Strictly displays history fetched directly from MySQL database.
     * If not connected to MySQL, shows an explicit error and no records.
     */
    public void showHistory() {
        if (!dbConnected) {
            System.out.println("[DB ERROR] Cannot show history: MySQL database is not connected.");
            return;
        }

        try {
            totalEarnings = dao.loadHistory(history);
            if (history.isEmpty()) {
                System.out.println("No vehicle has exited yet (0 records in database).");
            } else {
                for (String record : history) {
                    System.out.println(record);
                }
            }
            System.out.println("Total earnings: Rs " + totalEarnings);
        } catch (SQLException e) {
            System.out.println("[DB ERROR] Failed to query history from MySQL: " + e.getMessage());
        }
    }

    // ---------------- VEHICLE HISTORY & ADMIN PANEL ----------------

    private void requireDb() throws InvalidInputException {
        if (!dbConnected) throw new InvalidInputException("MySQL database is disconnected.");
    }

    public void showVehicleHistory(String number) throws VehicleNotFoundException, InvalidInputException {
        requireDb();
        String normalized = number.replace(" ", "").toUpperCase();
        if (normalized.isEmpty()) throw new InvalidInputException("Vehicle number cannot be empty.");
        try {
            List<String> lines = dao.getVehicleHistory(normalized);
            if (lines.isEmpty()) throw new VehicleNotFoundException("No parking history found for vehicle " + normalized);
            System.out.println("\n========== VEHICLE PARKING HISTORY ==========");
            for (String line : lines) System.out.println(line);
        } catch (SQLException e) {
            throw new InvalidInputException("Database error querying vehicle history: " + e.getMessage());
        }
    }

    public boolean verifyAdminPassword(String password) throws InvalidInputException {
        requireDb();
        try { return dao.verifyAdminPassword(password); }
        catch (SQLException e) { throw new InvalidInputException("Database error: " + e.getMessage()); }
    }

    public void changeAdminPassword(String newPassword) throws InvalidInputException {
        requireDb();
        if (newPassword == null || newPassword.trim().length() < 4)
            throw new InvalidInputException("Admin password must be at least 4 characters long.");
        try { dao.updateAdminPassword(newPassword.trim()); }
        catch (SQLException e) { throw new InvalidInputException("Database error: " + e.getMessage()); }
    }

    public void showMonthlyEarnings() throws InvalidInputException {
        requireDb();
        try {
            List<String> rows = dao.getMonthlyEarningsSummary();
            System.out.println("\n========== MONTHLY EARNINGS SUMMARY ==========");
            if (rows.isEmpty()) { System.out.println("No completed parking records found yet."); return; }
            System.out.printf("%-9s | %-10s | %-10s | %s%n", "Month", "Vehicles", "Hours", "Revenue");
            System.out.println("--------------------------------------------------");
            for (String row : rows) System.out.println(row);
            totalEarnings = dao.loadHistory(history);
            System.out.println("--------------------------------------------------\nAll-Time Total Revenue: Rs " + totalEarnings);
        } catch (SQLException e) {
            throw new InvalidInputException("Database error querying monthly earnings: " + e.getMessage());
        }
    }

    public void showMonthlyEarningsForMonth(int year, int month) throws InvalidInputException {
        requireDb();
        if (month < 1 || month > 12 || year < 2000 || year > 2100)
            throw new InvalidInputException("Please enter a valid year (2000-2100) and month (1-12).");
        try {
            List<String> rows = dao.getMonthlyEarningsByType(year, month);
            System.out.printf("%n====== MONTHLY REVENUE (%04d-%02d) ======%n", year, month);
            if (rows.isEmpty()) {
                System.out.printf("No completed parking records for %04d-%02d.%nTotal Monthly Earnings (%04d-%02d): Rs 0%n",
                        year, month, year, month);
                return;
            }
            System.out.printf("%-8s | %-10s | %-10s | %s%n", "Type", "Vehicles", "Hours", "Revenue");
            System.out.println("-----------------------------------------------");
            for (String row : rows) System.out.println(row);
        } catch (SQLException e) {
            throw new InvalidInputException("Database error querying monthly breakdown: " + e.getMessage());
        }
    }

    public void showAdminSummary() throws InvalidInputException {
        requireDb();
        try {
            System.out.println("\n========== ADMIN SYSTEM OVERVIEW ==========");
            System.out.println(dao.getAdminSystemSummary());
        } catch (SQLException e) {
            throw new InvalidInputException("Database error querying system summary: " + e.getMessage());
        }
    }
}
