import java.sql.*;
import java.util.*;

/**
 * Data Access Object (DAO) for MySQL database persistence.
 *
 * Implements the DAO Design Pattern:
 * All SQL interactions for slots, vehicles, and tickets are strictly managed here.
 */
public class ParkingDAO {

    /**
     * Initializes database tables and synchronizes physical slot definitions to the `slots` table.
     */
    public void initializeDatabase(ParkingSlot[][] slots) throws SQLException {
        DBConnection.ensureDatabaseAndTablesExist();
        syncSlots(slots);
    }

    /**
     * Synchronizes in-memory slot definitions with the MySQL `slots` table.
     */
    private void syncSlots(ParkingSlot[][] slots) throws SQLException {
        String insertSql = "INSERT IGNORE INTO slots (slot_id, floor_no, slot_no, slot_type, is_occupied) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(insertSql)) {
            for (ParkingSlot[] floor : slots) {
                for (ParkingSlot s : floor) {
                    ps.setString(1, s.getId());
                    ps.setInt(2, s.getFloor());
                    ps.setInt(3, s.getNumber());
                    ps.setString(4, s.getSlotType());
                    ps.setBoolean(5, !s.isEmpty());
                    ps.addBatch();
                }
            }
            ps.executeBatch();
        }
    }

    /**
     * Loads currently active tickets from MySQL into memory.
     */
    public void loadActiveTickets(ParkingSlot[][] slots, Map<String, Ticket> activeTickets) throws SQLException {
        activeTickets.clear();
        String query = "SELECT t.ticket_id, t.vehicle_number, t.slot_id, t.entry_minutes, t.entry_time, " +
                       "       v.vehicle_type, v.owner_name " +
                       "FROM tickets t " +
                       "JOIN vehicles v ON t.vehicle_number = v.vehicle_number " +
                       "WHERE t.status = 'ACTIVE'";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(query);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                int ticketId = rs.getInt("ticket_id");
                String vehicleNumber = rs.getString("vehicle_number");
                String slotId = rs.getString("slot_id");
                int entryMin = rs.getInt("entry_minutes");
                String entryTime = rs.getString("entry_time");
                String vType = rs.getString("vehicle_type");
                String owner = rs.getString("owner_name");

                ParkingSlot slot = findSlotById(slots, slotId);
                if (slot != null) {
                    Vehicle v = Vehicle.create(vType, vehicleNumber, owner);
                    slot.park(v);
                    Ticket ticket = new Ticket(ticketId, v, slot, entryMin, entryTime);
                    activeTickets.put(vehicleNumber, ticket);
                }
            }
        }
    }

    /**
     * Reads all completed tickets from MySQL, populates the history list, and computes total earnings.
     */
    public int loadHistory(List<String> history) throws SQLException {
        history.clear();
        int totalEarnings = 0;
        String query = "SELECT t.ticket_id, t.vehicle_number, v.vehicle_type, t.entry_time, t.exit_time, " +
                       "       t.charged_hours, t.total_fee " +
                       "FROM tickets t " +
                       "JOIN vehicles v ON t.vehicle_number = v.vehicle_number " +
                       "WHERE t.status = 'COMPLETED' " +
                       "ORDER BY t.ticket_id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(query);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                int ticketId = rs.getInt("ticket_id");
                String vehicleNumber = rs.getString("vehicle_number");
                String vType = rs.getString("vehicle_type");
                String entryTime = rs.getString("entry_time");
                String exitTime = rs.getString("exit_time");
                int hours = rs.getInt("charged_hours");
                int fee = rs.getInt("total_fee");
                totalEarnings += fee;

                history.add(String.format("#%d  %-12s %-6s %s -> %s  %2d hr  Rs %d",
                        ticketId, vehicleNumber, vType, entryTime, exitTime, hours, fee));
            }
        }
        return totalEarnings;
    }

    /**
     * Persists parking entry directly into MySQL database in an atomic transaction.
     */
    public int parkVehicle(Vehicle v, ParkingSlot slot, String entryTime, int entryMin) throws SQLException {
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            // 1. Insert/update vehicle details
            String vehSql = "INSERT INTO vehicles (vehicle_number, vehicle_type, owner_name) " +
                            "VALUES (?, ?, ?) " +
                            "ON DUPLICATE KEY UPDATE vehicle_type = VALUES(vehicle_type), owner_name = VALUES(owner_name)";
            try (PreparedStatement psVeh = conn.prepareStatement(vehSql)) {
                psVeh.setString(1, v.getNumber());
                psVeh.setString(2, v.getType());
                psVeh.setString(3, v.getOwnerName());
                psVeh.executeUpdate();
            }

            // 2. Mark slot as occupied
            String slotSql = "UPDATE slots SET is_occupied = TRUE WHERE slot_id = ?";
            try (PreparedStatement psSlot = conn.prepareStatement(slotSql)) {
                psSlot.setString(1, slot.getId());
                psSlot.executeUpdate();
            }

            // 3. Insert active ticket
            int generatedTicketId = -1;
            String ticketSql = "INSERT INTO tickets (vehicle_number, slot_id, entry_time, entry_minutes, status) " +
                               "VALUES (?, ?, ?, ?, 'ACTIVE')";
            try (PreparedStatement psTicket = conn.prepareStatement(ticketSql, Statement.RETURN_GENERATED_KEYS)) {
                psTicket.setString(1, v.getNumber());
                psTicket.setString(2, slot.getId());
                psTicket.setString(3, entryTime);
                psTicket.setInt(4, entryMin);
                psTicket.executeUpdate();

                try (ResultSet keys = psTicket.getGeneratedKeys()) {
                    if (keys.next()) {
                        generatedTicketId = keys.getInt(1);
                    }
                }
            }

            conn.commit();
            return generatedTicketId;
        } catch (SQLException e) {
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ex) { /* ignore */ }
            }
            throw e;
        } finally {
            if (conn != null) {
                try { conn.setAutoCommit(true); conn.close(); } catch (SQLException ex) { /* ignore */ }
            }
        }
    }

    /**
     * Completes parking session and records exit in MySQL database within an atomic transaction.
     */
    public void exitVehicle(int ticketId, String slotId, String exitTime, int durationMin, int chargedHours, int totalFee)
            throws SQLException {
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            // 1. Update ticket record
            String ticketSql = "UPDATE tickets SET exit_time = ?, duration_minutes = ?, charged_hours = ?, " +
                               "total_fee = ?, status = 'COMPLETED', exited_at = CURRENT_TIMESTAMP WHERE ticket_id = ?";
            try (PreparedStatement psTicket = conn.prepareStatement(ticketSql)) {
                psTicket.setString(1, exitTime);
                psTicket.setInt(2, durationMin);
                psTicket.setInt(3, chargedHours);
                psTicket.setInt(4, totalFee);
                psTicket.setInt(5, ticketId);
                psTicket.executeUpdate();
            }

            // 2. Free slot
            String slotSql = "UPDATE slots SET is_occupied = FALSE WHERE slot_id = ?";
            try (PreparedStatement psSlot = conn.prepareStatement(slotSql)) {
                psSlot.setString(1, slotId);
                psSlot.executeUpdate();
            }

            conn.commit();
        } catch (SQLException e) {
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ex) { /* ignore */ }
            }
            throw e;
        } finally {
            if (conn != null) {
                try { conn.setAutoCommit(true); conn.close(); } catch (SQLException ex) { /* ignore */ }
            }
        }
    }

    public ParkingSlot findSlotById(ParkingSlot[][] slots, String slotId) {
        for (ParkingSlot[] floor : slots) {
            for (ParkingSlot s : floor) {
                if (s.getId().equalsIgnoreCase(slotId)) {
                    return s;
                }
            }
        }
        return null;
    }

    // ---------------- ADMIN PANEL & REPORTING QUERIES ----------------

    public boolean verifyAdminPassword(String password) throws SQLException {
        String sql = "SELECT admin_password FROM admin_config WHERE id = 1";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() && rs.getString("admin_password").equals(password);
        }
    }

    public void updateAdminPassword(String newPassword) throws SQLException {
        String sql = "UPDATE admin_config SET admin_password = ? WHERE id = 1";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newPassword);
            ps.executeUpdate();
        }
    }

    public List<String> getMonthlyEarningsSummary() throws SQLException {
        List<String> rows = new ArrayList<>();
        String sql = "SELECT YEAR(COALESCE(exited_at, created_at)) AS yr, " +
                     "       MONTH(COALESCE(exited_at, created_at)) AS mo, " +
                     "       COUNT(*) AS visits, COALESCE(SUM(charged_hours), 0) AS hrs, " +
                     "       COALESCE(SUM(total_fee), 0) AS rev " +
                     "FROM tickets WHERE status = 'COMPLETED' GROUP BY yr, mo ORDER BY yr DESC, mo DESC";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(String.format("%04d-%02d   | %-10d | %-10d | Rs %d",
                        rs.getInt("yr"), rs.getInt("mo"), rs.getInt("visits"), rs.getInt("hrs"), rs.getInt("rev")));
            }
        }
        return rows;
    }

    public List<String> getMonthlyEarningsByType(int year, int month) throws SQLException {
        List<String> rows = new ArrayList<>();
        String sql = "SELECT v.vehicle_type, COUNT(*) AS visits, COALESCE(SUM(t.charged_hours), 0) AS hrs, " +
                     "       COALESCE(SUM(t.total_fee), 0) AS rev " +
                     "FROM tickets t JOIN vehicles v ON t.vehicle_number = v.vehicle_number " +
                     "WHERE t.status = 'COMPLETED' AND YEAR(COALESCE(t.exited_at, t.created_at)) = ? " +
                     "  AND MONTH(COALESCE(t.exited_at, t.created_at)) = ? " +
                     "GROUP BY v.vehicle_type ORDER BY v.vehicle_type ASC";
        int total = 0;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, year);
            ps.setInt(2, month);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int rev = rs.getInt("rev");
                    total += rev;
                    rows.add(String.format("%-8s | %-10d | %-10d | Rs %d",
                            rs.getString("vehicle_type"), rs.getInt("visits"), rs.getInt("hrs"), rev));
                }
            }
        }
        if (!rows.isEmpty()) {
            rows.add("-----------------------------------------------");
            rows.add(String.format("Total Monthly Earnings (%04d-%02d): Rs %d", year, month, total));
        }
        return rows;
    }

    public List<String> getVehicleHistory(String vehicleNumber) throws SQLException {
        List<String> lines = new ArrayList<>();
        String sql = "SELECT v.vehicle_type, v.owner_name, t.ticket_id, t.slot_id, t.entry_time, " +
                     "       t.exit_time, t.charged_hours, t.total_fee, t.status, DATE(t.created_at) AS dt " +
                     "FROM tickets t JOIN vehicles v ON t.vehicle_number = v.vehicle_number " +
                     "WHERE t.vehicle_number = ? ORDER BY t.ticket_id ASC";
        int visits = 0, totalHours = 0, totalPaid = 0;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, vehicleNumber);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (visits == 0) {
                        lines.add(String.format("Vehicle : %s (%s) | Owner: %s",
                                vehicleNumber, rs.getString("vehicle_type"), rs.getString("owner_name")));
                        lines.add("--------------------------------------------------------------------------------");
                        lines.add(String.format("%-6s %-8s %-12s %-7s %-7s %-6s %-8s %s",
                                "Ticket", "Slot", "Date", "Entry", "Exit", "Hours", "Fee", "Status"));
                        lines.add("--------------------------------------------------------------------------------");
                    }
                    visits++;
                    String status = rs.getString("status");
                    boolean done = "COMPLETED".equalsIgnoreCase(status);
                    int hrs = rs.getInt("charged_hours"), fee = rs.getInt("total_fee");
                    if (done) { totalHours += hrs; totalPaid += fee; }
                    lines.add(String.format("#%-5d %-8s %-12s %-7s %-7s %-6s %-8s %s",
                            rs.getInt("ticket_id"), rs.getString("slot_id"),
                            rs.getString("dt") != null ? rs.getString("dt") : "-",
                            rs.getString("entry_time"),
                            done && rs.getString("exit_time") != null ? rs.getString("exit_time") : "-",
                            done ? String.valueOf(hrs) : "-", done ? ("Rs " + fee) : "-", status));
                }
            }
        }
        if (visits > 0) {
            lines.add("--------------------------------------------------------------------------------");
            lines.add(String.format("Total Visits: %d | Completed Hours: %d | Total Paid: Rs %d",
                    visits, totalHours, totalPaid));
        }
        return lines;
    }

    public String getAdminSystemSummary() throws SQLException {
        String sql = "SELECT (SELECT COUNT(*) FROM slots) AS total_slots, " +
                     "       (SELECT COALESCE(SUM(is_occupied), 0) FROM slots) AS occ_slots, " +
                     "       (SELECT COUNT(*) FROM vehicles) AS total_veh, " +
                     "       (SELECT COUNT(*) FROM tickets WHERE status = 'ACTIVE') AS active_cnt, " +
                     "       (SELECT COUNT(*) FROM tickets WHERE status = 'COMPLETED') AS comp_cnt, " +
                     "       (SELECT COALESCE(SUM(total_fee), 0) FROM tickets WHERE status = 'COMPLETED') AS rev";
        try (Connection conn = DBConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                int total = rs.getInt("total_slots"), occ = rs.getInt("occ_slots");
                return String.format(
                        "Total Slots        : %d (Occupied: %d, Free: %d)%n" +
                        "Registered Vehicles: %d%nActive Tickets     : %d%n" +
                        "Completed Tickets  : %d%nAll-Time Revenue   : Rs %d",
                        total, occ, (total - occ), rs.getInt("total_veh"),
                        rs.getInt("active_cnt"), rs.getInt("comp_cnt"), rs.getInt("rev"));
            }
        }
        return "";
    }
}
