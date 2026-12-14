import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.sql.*;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * DBConnection manages the JDBC connection lifecycle to MySQL.
 *
 * Responsibilities:
 * 1. Configuration: Reads host, port, credentials from `db.properties`.
 * 2. Driver Loading: Auto-loads MySQL JDBC driver from classpath OR dynamically from `lib/`.
 * 3. Server Connection & DB Creation: Connects to MySQL server first and explicitly executes
 *    `CREATE DATABASE IF NOT EXISTS parking_system` so the database is guaranteed to exist in MySQL CLI.
 * 4. Table Initialization: Auto-creates `slots`, `vehicles`, and `tickets` tables.
 */
public class DBConnection {

    private static String url = "jdbc:mysql://localhost:3306/parking_system?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    private static String user = "root";
    private static String password = "bhgarg2b";
    private static boolean driverLoaded = false;

    static {
        loadProperties();
        loadDriver();
    }

    /**
     * Reads external configuration from `db.properties`.
     */
    public static void loadProperties() {
        File propFile = new File("db.properties");
        Properties props = new Properties();
        if (propFile.exists()) {
            try (InputStream in = new FileInputStream(propFile)) {
                props.load(in);
                url = props.getProperty("db.url", url);
                user = props.getProperty("db.user", user);
                password = props.getProperty("db.password", password);
            } catch (Exception e) {
                System.err.println("Note: Using default database connection properties (" + e.getMessage() + ")");
            }
        }
    }

    /**
     * Saves updated credentials (e.g. password entered by user) back to `db.properties`.
     */
    public static void saveProperties() {
        try {
            File propFile = new File("db.properties");
            Properties props = new Properties();
            props.setProperty("db.url", url);
            props.setProperty("db.user", user);
            props.setProperty("db.password", password);
            try (FileOutputStream out = new FileOutputStream(propFile)) {
                props.store(out, "Updated by Smart Parking System");
            }
        } catch (Exception e) {
            System.err.println("Note: Could not save db.properties: " + e.getMessage());
        }
    }

    /**
     * Registers MySQL JDBC Driver.
     * 1. First tries loading from the system classpath.
     * 2. If not found, dynamically scans the `lib/` directory for any MySQL connector JAR,
     *    loads it at runtime, and registers it via a DriverShim with DriverManager.
     */
    private static void loadDriver() {
        // Step 1: Check standard classpath
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            driverLoaded = true;
            return;
        } catch (ClassNotFoundException ignored) {}

        try {
            Class.forName("com.mysql.jdbc.Driver");
            driverLoaded = true;
            return;
        } catch (ClassNotFoundException ignored) {}

        // Step 2: Fallback - dynamically load from lib/ folder
        try {
            File libDir = new File("lib");
            if (libDir.exists() && libDir.isDirectory()) {
                File[] jars = libDir.listFiles((dir, name) -> name.endsWith(".jar") && name.toLowerCase().contains("mysql"));
                if (jars != null && jars.length > 0) {
                    File jarFile = jars[0];
                    URL jarUrl = jarFile.toURI().toURL();
                    URLClassLoader loader = new URLClassLoader(new URL[]{jarUrl}, DBConnection.class.getClassLoader());

                    Class<?> driverClass = null;
                    try {
                        driverClass = Class.forName("com.mysql.cj.jdbc.Driver", true, loader);
                    } catch (ClassNotFoundException e) {
                        driverClass = Class.forName("com.mysql.jdbc.Driver", true, loader);
                    }

                    Driver realDriver = (Driver) driverClass.getDeclaredConstructor().newInstance();
                    DriverManager.registerDriver(new DriverShim(realDriver));
                    driverLoaded = true;
                }
            }
        } catch (Exception e) {
            driverLoaded = false;
        }
    }

    /**
     * Extracts database name from JDBC URL (e.g., "parking_system").
     */
    public static String getDatabaseName() {
        try {
            int slashIdx = url.indexOf("//");
            if (slashIdx != -1) {
                int pathStart = url.indexOf('/', slashIdx + 2);
                if (pathStart != -1) {
                    int qIdx = url.indexOf('?', pathStart);
                    if (qIdx != -1) {
                        return url.substring(pathStart + 1, qIdx);
                    } else {
                        return url.substring(pathStart + 1);
                    }
                }
            }
        } catch (Exception e) {
            // fallback
        }
        return "parking_system";
    }

    /**
     * Constructs server-level URL without database name (e.g., "jdbc:mysql://localhost:3306/?...").
     */
    public static String getServerUrl() {
        try {
            int slashIdx = url.indexOf("//");
            if (slashIdx != -1) {
                int pathStart = url.indexOf('/', slashIdx + 2);
                if (pathStart != -1) {
                    int qIdx = url.indexOf('?', pathStart);
                    String params = (qIdx != -1) ? url.substring(qIdx) : "";
                    return url.substring(0, pathStart + 1) + params;
                }
            }
        } catch (Exception e) {
            // fallback
        }
        return "jdbc:mysql://localhost:3306/?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    }

    /**
     * Connects to the specific database URL (including database name).
     */
    public static Connection getConnection() throws SQLException {
        if (!driverLoaded) {
            loadDriver();
            if (!driverLoaded) {
                throw new SQLException("MySQL JDBC Driver not found on classpath or in lib/ directory.");
            }
        }
        return DriverManager.getConnection(url, user, password);
    }

    /**
     * 1. Connects to MySQL server root and executes `CREATE DATABASE IF NOT EXISTS <dbName>`.
     * 2. Connects to the created database and auto-creates all required tables (`slots`, `vehicles`, `tickets`).
     */
    public static void ensureDatabaseAndTablesExist() throws SQLException {
        if (!driverLoaded) {
            loadDriver();
            if (!driverLoaded) {
                throw new SQLException("MySQL JDBC Driver not found on classpath or in lib/ directory.");
            }
        }

        String serverUrl = getServerUrl();
        String dbName = getDatabaseName();

        // Step 1: Connect to MySQL server and explicitly create database
        try (Connection serverConn = DriverManager.getConnection(serverUrl, user, password);
             Statement stmt = serverConn.createStatement()) {
            stmt.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + dbName + "`");
        }

        // Step 2: Connect to the database and create tables
        try (Connection dbConn = getConnection();
             Statement stmt = dbConn.createStatement()) {

            // Table 1: slots
            stmt.executeUpdate(
                "CREATE TABLE IF NOT EXISTS slots (" +
                "  slot_id VARCHAR(20) PRIMARY KEY," +
                "  floor_no INT NOT NULL," +
                "  slot_no INT NOT NULL," +
                "  slot_type VARCHAR(10) NOT NULL," +
                "  is_occupied BOOLEAN DEFAULT FALSE" +
                ")"
            );

            // Table 2: vehicles
            stmt.executeUpdate(
                "CREATE TABLE IF NOT EXISTS vehicles (" +
                "  vehicle_number VARCHAR(20) PRIMARY KEY," +
                "  vehicle_type VARCHAR(10) NOT NULL," +
                "  owner_name VARCHAR(100) NOT NULL" +
                ")"
            );

            // Table 3: tickets
            stmt.executeUpdate(
                "CREATE TABLE IF NOT EXISTS tickets (" +
                "  ticket_id INT AUTO_INCREMENT PRIMARY KEY," +
                "  vehicle_number VARCHAR(20) NOT NULL," +
                "  slot_id VARCHAR(20) NOT NULL," +
                "  entry_time VARCHAR(20) NOT NULL," +
                "  entry_minutes INT NOT NULL," +
                "  exit_time VARCHAR(20) DEFAULT NULL," +
                "  duration_minutes INT DEFAULT NULL," +
                "  charged_hours INT DEFAULT NULL," +
                "  total_fee INT DEFAULT NULL," +
                "  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'," +
                "  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
                "  exited_at TIMESTAMP NULL DEFAULT NULL," +
                "  FOREIGN KEY (vehicle_number) REFERENCES vehicles(vehicle_number)," +
                "  FOREIGN KEY (slot_id) REFERENCES slots(slot_id)" +
                ")"
            );

            // Ensure exited_at column exists on pre-existing tickets tables
            DatabaseMetaData meta = dbConn.getMetaData();
            try (ResultSet cols = meta.getColumns(dbName, null, "tickets", "exited_at")) {
                if (!cols.next()) {
                    stmt.executeUpdate("ALTER TABLE tickets ADD COLUMN exited_at TIMESTAMP NULL DEFAULT NULL");
                }
            }

            // Table 4: admin_config
            stmt.executeUpdate(
                "CREATE TABLE IF NOT EXISTS admin_config (" +
                "  id INT PRIMARY KEY DEFAULT 1," +
                "  admin_password VARCHAR(100) NOT NULL" +
                ")"
            );
            stmt.executeUpdate(
                "INSERT IGNORE INTO admin_config (id, admin_password) VALUES (1, 'admin123')"
            );
        }
    }

    public static void setPassword(String newPassword) {
        password = newPassword;
    }

    public static String getUrl()      { return url; }
    public static String getUser()     { return user; }
    public static String getPassword() { return password; }
}

/**
 * DriverShim is an adapter that enables DriverManager to use a Driver loaded by a custom URLClassLoader.
 */
class DriverShim implements Driver {
    private final Driver driver;

    DriverShim(Driver d) {
        this.driver = d;
    }

    @Override
    public boolean acceptsURL(String u) throws SQLException {
        return driver.acceptsURL(u);
    }

    @Override
    public Connection connect(String u, Properties p) throws SQLException {
        return driver.connect(u, p);
    }

    @Override
    public int getMajorVersion() {
        return driver.getMajorVersion();
    }

    @Override
    public int getMinorVersion() {
        return driver.getMinorVersion();
    }

    @Override
    public DriverPropertyInfo[] getPropertyInfo(String u, Properties p) throws SQLException {
        return driver.getPropertyInfo(u, p);
    }

    @Override
    public boolean jdbcCompliant() {
        return driver.jdbcCompliant();
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        return driver.getParentLogger();
    }
}
