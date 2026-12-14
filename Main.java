import java.sql.SQLException;
import java.util.Scanner;

/**
 * Main application entry point for the Smart Parking Management System.
 * Requires an active MySQL database connection so all parking data is strictly persisted.
 */
public class Main {
    private static final Scanner sc = new Scanner(System.in);

    public static void main(String[] args) {
        System.out.println("=====================================");
        System.out.println("     WELCOME TO SMART PARKING        ");
        System.out.println("=====================================");

        ParkingLot lot = null;

        // Establish and verify connection to MySQL
        while (lot == null) {
            try {
                // Ensure MySQL database 'parking_system' and its tables exist
                DBConnection.ensureDatabaseAndTablesExist();
                // Initialize parking lot with 2 floors (4 bike, 5 car, 2 truck slots per floor)
                lot = new ParkingLot(2, 4, 5, 2);
            } catch (SQLException e) {
                System.out.println("\n=======================================================");
                System.out.println("  [MYSQL CONNECTION REQUIRED]");
                System.out.println("  Could not connect to MySQL: " + e.getMessage());
                System.out.println("  Current User: " + DBConnection.getUser());
                System.out.println("  Target DB   : " + DBConnection.getDatabaseName());
                System.out.println("=======================================================");
                System.out.print("Enter your MySQL root password (or type 'quit' to exit): ");

                if (!sc.hasNextLine()) {
                    System.out.println("\nInput stream closed. Exiting.");
                    return;
                }
                String input = sc.nextLine().trim();
                if (input.equalsIgnoreCase("quit")) {
                    System.out.println("Exiting application.");
                    return;
                }

                // Update runtime password and test connection
                DBConnection.setPassword(input);
                try {
                    DBConnection.ensureDatabaseAndTablesExist();
                    DBConnection.saveProperties(); // Save working password to db.properties
                    System.out.println("\n[SUCCESS] Connected to MySQL and updated db.properties!");
                    lot = new ParkingLot(2, 4, 5, 2);
                } catch (SQLException ex) {
                    System.out.println("[ERROR] Failed to connect with entered password: " + ex.getMessage());
                }
            }
        }

        System.out.println("\nDatabase Status : CONNECTED (MySQL: " + DBConnection.getDatabaseName() + ")");
        printRates();

        // Main interactive loop
        while (true) {
            System.out.println("\n----------- MENU -----------");
            System.out.println("1. Show empty / occupied slots");
            System.out.println("2. Park a vehicle");
            System.out.println("3. Exit a vehicle (pay)");
            System.out.println("4. Find a vehicle");
            System.out.println("5. List parked vehicles");
            System.out.println("6. History & total earnings");
            System.out.println("7. Show rates");
            System.out.println("8. Vehicle history (by number plate)");
            System.out.println("9. Admin Panel");
            System.out.println("0. Quit");

            try {
                int choice = readInt("Enter choice: ");
                switch (choice) {
                    case 1: lot.showAvailability(); break;
                    case 2: parkFlow(lot); break;
                    case 3: exitFlow(lot); break;
                    case 4: lot.findVehicle(readLine("Vehicle number: ")); break;
                    case 5: lot.listParked(); break;
                    case 6: lot.showHistory(); break;
                    case 7: printRates(); break;
                    case 8: lot.showVehicleHistory(readLine("Vehicle number plate: ")); break;
                    case 9: adminPanelFlow(lot); break;
                    case 0:
                        System.out.println("Thank you! Goodbye.");
                        return;
                    default:
                        System.out.println("Invalid choice, try 0-9.");
                }
            } catch (ParkingFullException | VehicleNotFoundException | InvalidInputException e) {
                System.out.println("ERROR: " + e.getMessage());
            }
        }
    }

    private static void parkFlow(ParkingLot lot) throws ParkingFullException, InvalidInputException {
        System.out.println("Vehicle type: 1. Bike  2. Car  3. Truck");
        int type = readInt("Choose type: ");
        String number = readVehicleNumber();
        String owner = readLine("Owner name: ");
        if (owner.isEmpty()) {
            throw new InvalidInputException("Owner name cannot be empty.");
        }

        Vehicle v;
        switch (type) {
            case 1: v = new Bike(number, owner); break;
            case 2: v = new Car(number, owner); break;
            case 3: v = new Truck(number, owner); break;
            default: throw new InvalidInputException("Vehicle type must be 1, 2 or 3.");
        }

        String entry = readLine("Entry time (HH:MM, 24-hr): ");
        Ticket t = lot.parkVehicle(v, entry);

        System.out.println("\nParked successfully!");
        System.out.println("Ticket #" + t.getTicketId() + " | Slot " + t.getSlot().getId()
                + " | Entry " + t.getEntryTime());
    }

    private static void exitFlow(ParkingLot lot) throws VehicleNotFoundException, InvalidInputException {
        String number = readLine("Vehicle number: ");
        String exit = readLine("Exit time (HH:MM, 24-hr): ");
        System.out.println(lot.exitVehicle(number, exit));
    }

    private static void printRates() {
        System.out.println("\nRATES (any started hour = full hour)");
        System.out.println("  Bike : Rs 20 first hour, Rs 10 each extra hour");
        System.out.println("  Car  : Rs 40 first hour, Rs 20 each extra hour");
        System.out.println("  Truck: Rs 80 first hour, Rs 40 each extra hour");
    }

    private static void adminPanelFlow(ParkingLot lot) throws InvalidInputException {
        if (!lot.verifyAdminPassword(readLine("Enter admin password: "))) {
            throw new InvalidInputException("Invalid admin password! Access denied.");
        }
        System.out.println("\n[ADMIN] Access granted.");
        while (true) {
            System.out.println("\n-------- ADMIN PANEL --------");
            System.out.println("1. System overview & slot status");
            System.out.println("2. Monthly earnings & revenue (all months)");
            System.out.println("3. Monthly earnings breakdown (specific month)");
            System.out.println("4. Vehicle parking history (by number plate)");
            System.out.println("5. List currently parked vehicles");
            System.out.println("6. Change admin password");
            System.out.println("0. Back to main menu");
            try {
                switch (readInt("Admin choice: ")) {
                    case 1: lot.showAdminSummary(); lot.showAvailability(); break;
                    case 2: lot.showMonthlyEarnings(); break;
                    case 3: lot.showMonthlyEarningsForMonth(readInt("Enter year (e.g. 2026): "), readInt("Enter month (1-12): ")); break;
                    case 4: lot.showVehicleHistory(readLine("Vehicle number plate: ")); break;
                    case 5: lot.listParked(); break;
                    case 6: lot.changeAdminPassword(readLine("Enter new admin password (min 4 chars): "));
                            System.out.println("Admin password updated successfully."); break;
                    case 0: return;
                    default: System.out.println("Invalid choice, try 0-6.");
                }
            } catch (VehicleNotFoundException | InvalidInputException e) {
                System.out.println("ERROR: " + e.getMessage());
            }
        }
    }

    // ---------- Input helpers with validation ----------
    private static String readLine(String prompt) {
        System.out.print(prompt);
        if (!sc.hasNextLine()) {
            System.out.println("\nInput closed. Exiting.");
            System.exit(0);
        }
        return sc.nextLine().trim();
    }

    private static int readInt(String prompt) throws InvalidInputException {
        String s = readLine(prompt);
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new InvalidInputException("'" + s + "' is not a valid number.");
        }
    }

    private static String readVehicleNumber() throws InvalidInputException {
        String num = readLine("Vehicle number (e.g. MH12AB1234): ").replace(" ", "").toUpperCase();

        if (num.length() < 6 || num.length() > 10) {
            throw new InvalidInputException("Vehicle number must be 6-10 characters long.");
        }

        if (!Character.isLetter(num.charAt(0)) || !Character.isLetter(num.charAt(1))) {
            throw new InvalidInputException("Vehicle number must start with 2 letters (state code).");
        }

        if (!Character.isDigit(num.charAt(2))) {
            throw new InvalidInputException("3rd character must be a digit (district code).");
        }
        for (int i = 3; i < num.length(); i++) {
            char c = num.charAt(i);
            if (!Character.isLetter(c) && !Character.isDigit(c)) {
                throw new InvalidInputException("Vehicle number must contain only letters and digits.");
            }
        }
        return num;
    }
}
