# Quick Slot — Smart Parking Management System

A console-based **Smart Parking Management System** built in **Core Java** and **MySQL (JDBC)** using the **DAO Design Pattern**. It automates multi-floor slot allocation, calculates duration-based parking fees (including overnight stays), tracks vehicle parking history, and provides a password-protected Admin Panel for monthly revenue reporting.
---
## Features

- **Multi-Floor Slot Management**: Tracks `BIKE`, `CAR`, and `TRUCK` slots across multiple floors (default: 2 floors with 4 Bike, 5 Car, and 2 Truck slots per floor).    
- **Category-Based Billing**:
  - **Bike**: Rs 20 first hour, Rs 10 each extra hour
  - **Car**: Rs 40 first hour, Rs 20 each extra hour
  - **Truck**: Rs 80 first hour, Rs 40 each extra hour
  - Any started hour is rounded up to a full hour (minimum 1 hour), with overnight wrap-around support.
- **Duplicate Parking Prevention**: Prevents parking a vehicle that is already active in the lot.
- **Vehicle Search & Listing**: Find any currently parked vehicle by number plate or list all parked vehicles sorted by type and slot ID.
- **Complete Vehicle History**: View all `ACTIVE` and `COMPLETED` parking sessions for any vehicle number plate, including total visits, hours, and total fees paid.
- **Password-Protected Admin Panel** (default password: `admin123`):
  - System overview (slots, registered vehicles, active/completed tickets, all-time revenue)
  - Monthly earnings & revenue summary (all months)
  - Monthly earnings breakdown by vehicle type for a specific year and month
  - Vehicle parking history lookup
  - Change admin password (persisted in MySQL)
- **Auto-Setup & Schema Migration**: Automatically creates the `parking_system` database and tables on startup, and safely migrates existing `tickets` tables if `exited_at` is missing.

---

## Project Structure

```text
ParkingSystem/
├── lib/
│   └── mysql-connector-j-8.4.0.jar   # MySQL Type 4 JDBC Driver
├── Main.java                         # CLI menu, input validation & Admin Panel flow
├── ParkingLot.java                   # Core controller, 2D slot grid & HashMap active tickets
├── ParkingDAO.java                   # JDBC DAO layer (ACID transactions & SQL queries)
├── DBConnection.java                 # Dynamic driver loading, properties & schema setup
├── Vehicle.java                      # Abstract base class & factory method
├── Bike.java                         # Bike subclass (Rs 20 / Rs 10)
├── Car.java                          # Car subclass (Rs 40 / Rs 20)
├── Truck.java                        # Truck subclass (Rs 80 / Rs 40)
├── ParkingSlot.java                  # Slot entity (floor, number, type, occupancy)
├── Ticket.java                       # Ticket entity with overloaded constructors
├── TimeUtil.java                     # 24-hr time parsing, overnight duration & billing hours
├── ParkingFullException.java         # Custom checked exception
├── VehicleNotFoundException.java     # Custom checked exception
├── InvalidInputException.java        # Custom checked exception
├── db.properties                     # MySQL connection configuration
└── schema.sql                        # MySQL database schema
```

---

## Database Schema (`parking_system`)

- **`slots`**: `slot_id` (PK), `floor_no`, `slot_no`, `slot_type`, `is_occupied`
- **`vehicles`**: `vehicle_number` (PK), `vehicle_type`, `owner_name`
- **`tickets`**: `ticket_id` (PK, Auto Increment), `vehicle_number` (FK), `slot_id` (FK), `entry_time`, `entry_minutes`, `exit_time`, `duration_minutes`, `charged_hours`, `total_fee`, `status`, `created_at`, `exited_at`
- **`admin_config`**: `id` (PK), `admin_password` (seeded with `admin123`)

---

## Prerequisites

- **Java JDK** (8 or higher)
- **MySQL Server** running on `localhost:3306`

---

## Setup & Running

1. **Configure database credentials** (optional) in `db.properties`:
   ```properties
   db.url=jdbc:mysql://localhost:3306/parking_system?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
   db.user=root
   db.password=your_password
   ```
   *(If the password in `db.properties` fails on launch, the CLI will prompt you for your MySQL password and save it automatically.)*

2. **Compile**:
   ```bash
   javac -cp ".;lib/mysql-connector-j-8.4.0.jar" *.java
   ```

3. **Run**:
   ```bash
   java -cp ".;lib/mysql-connector-j-8.4.0.jar" Main
   ```

---

## Menu Overview

### Main Menu
```text
1. Show empty / occupied slots
2. Park a vehicle
3. Exit a vehicle (pay)
4. Find a vehicle
5. List parked vehicles
6. History & total earnings
7. Show rates
8. Vehicle history (by number plate)
9. Admin Panel
0. Quit
```

### Admin Panel (`default password: admin123`)
```text
1. System overview & slot status
2. Monthly earnings & revenue (all months)
3. Monthly earnings breakdown (specific month)
4. Vehicle parking history (by number plate)
5. List currently parked vehicles
6. Change admin password
0. Back to main menu
```

---

## Core Java & JDBC Concepts Used

- **OOP**: Abstraction & Hierarchical Inheritance (`Vehicle` → `Bike`, `Car`, `Truck`), Runtime Polymorphism (`calculateFee`), Encapsulation, Constructor Overloading (`Ticket`), Factory Method (`Vehicle.create`).
- **Collections & Arrays**: `ParkingSlot[][]` 2D grid, `HashMap<String, Ticket>` for *O(1)* active lookups, `ArrayList<String>` for logs/reports, `Comparator<Ticket>` for sorting.
- **Exception Handling**: Custom checked exceptions (`ParkingFullException`, `VehicleNotFoundException`, `InvalidInputException`), multi-catch blocks, `try-with-resources`.
- **JDBC & MySQL**: `PreparedStatement`, ACID transactions (`setAutoCommit(false)`, `commit()`, `rollback()`), `DatabaseMetaData` schema migration, SQL `JOIN` and `GROUP BY` aggregations, and dynamic JAR loading via `URLClassLoader` + `DriverShim`.
- **File I/O**: `Properties` with `FileInputStream` / `FileOutputStream` for `db.properties`.

---
## Project Team

- **Supervisor**: Dr. Heena Wadhwa (Dept. of CSE, Chitkara University, Punjab)
- **Bharat Garg** (Roll No: `2510991110`)
- **Utkarsh** (Roll No: `2510990113`)
- **Krish Singla** (Roll No: `2510990894`)
