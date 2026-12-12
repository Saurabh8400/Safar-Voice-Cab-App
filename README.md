# Safar — Full-Stack Cab Booking Platform

Built with **Java 17 + Spring Boot 3**, **MySQL 8**, **Spring WebSocket (STOMP/SockJS)**, **JWT Security**, and a bundled **Safar Web UI** (no Node.js, Docker, C++, or Leaflet.js required).

## Features
- **Customer Portal**:
  - Register/Login (JWT) + One-Click Demo Login
  - OpenStreetMap Nominatim location search, Browser Live GPS, and interactive Safar Route Map with click-to-pin Pickup & Dropoff + city landmarks
  - Real-time Fare Estimation across 5 categories (`AUTO`, `MINI`, `SEDAN`, `SUV`, `LUXURY`) with dynamic surge & promo codes (`WELCOME50`, `RIDE20`, `BLR10`)
  - Booking Lifecycle Stepper (`REQUESTED` → `DRIVER_ASSIGNED` → `ARRIVING` → `IN_PROGRESS` → `COMPLETED` / `CANCELLED`)
  - 4-Digit Ride OTP verification
  - Live GPS Location Tracking over WebSockets (`/topic/rides/{rideId}/location`) with OSRM road route & breadcrumb trail
  - Payment Gateway Checkout (`UPI`, `CARD`, `WALLET`, `CASH`, plus failure simulation & auto-refund on cancellation)
  - Safar Wallet with Top-up & Transaction Ledger
  - Post-ride 5-Star Rating & Feedback + Ride History
- **Driver / Partner Console**:
  - Online/Offline Availability toggle
  - Open Ride Requests queue + Accept Ride
  - Trip Execution: Mark Arrived → Verify 4-digit OTP → Start Trip → Complete Trip
  - Live GPS Broadcaster (click map, stream real device GPS, or use Auto-Drive Road Simulation)
  - Manage Cabs (Add, Maintenance toggle, Remove)
  - Earnings & Rating Dashboard
- **Admin Control Center**:
  - Full authority over Fleet & Cabs, Drivers, Customers, Bookings, Revenue & Payments, Promotions, and Administrators
  - Create & manage Admin accounts (`Create Account → Admin` directly, or `+ Create Admin` inside the Admin portal)
  - Onboard/edit/suspend/remove Drivers & Customers, adjust Customer wallets, assign/force-cancel Bookings, and manage Promo Codes

---

## Prerequisites
- **Java 17** (JDK 17+)
- **Apache Maven 3.8+**
- **MySQL 8.0+** (installed locally — no Docker or Node.js required)

---

## 1. Install & Configure MySQL Locally

### Install MySQL 8
- **Windows**: Download and install **MySQL Community Server 8.0+** from [dev.mysql.com/downloads/installer](https://dev.mysql.com/downloads/installer/), and ensure the `MySQL80` Windows service is running (`net start MySQL80`).
- **macOS (Homebrew)**:
  ```bash
  brew install mysql
  brew services start mysql
  ```
- **Ubuntu / Debian**:
  ```bash
  sudo apt update && sudo apt install -y mysql-server
  sudo systemctl enable --now mysql
  ```

### Create Database & User
Connect to your local MySQL server as `root`:
```bash
mysql -u root -p
```
Run the following SQL statements (or import `backend/src/main/resources/schema.sql`):
```sql
CREATE DATABASE IF NOT EXISTS safar_db;
CREATE USER IF NOT EXISTS 'safar'@'localhost' IDENTIFIED BY 'safar_password';
GRANT ALL PRIVILEGES ON safar_db.* TO 'safar'@'localhost';
FLUSH PRIVILEGES;
```
> **Alternative:** You can use your existing `root` MySQL account by overriding `MYSQL_USER` and `MYSQL_PASSWORD` environment variables before starting the application.

Default database connection in `backend/src/main/resources/application.properties`:
- **URL**: `jdbc:mysql://localhost:3306/safar_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC`
- **Username**: `safar` (override with `MYSQL_USER`)
- **Password**: `safar_password` (override with `MYSQL_PASSWORD`)

---

## 2. Run Safar Application (Java 17 + Spring Boot)

```bash
cd backend
mvn spring-boot:run
```
If using custom MySQL credentials (for example, `root`):
- **PowerShell (Windows)**:
  ```powershell
  $env:MYSQL_USER="root"
  $env:MYSQL_PASSWORD="your_mysql_password"
  mvn spring-boot:run
  ```
- **macOS / Linux**:
  ```bash
  MYSQL_USER=root MYSQL_PASSWORD=your_mysql_password mvn spring-boot:run
  ```

Once started, open **`http://localhost:8080`** in your browser. Spring Boot serves the bundled Safar UI, REST APIs, and STOMP/SockJS WebSockets on port `8080`, and automatically seeds demo data on first startup.

Run automated integration tests:
```bash
cd backend
mvn test
```

---

## Demo Credentials (Password: `password123`)
- **Customer**: `customer@safar.com`
- **Driver**: `driver@safar.com`
- **Admin**: `admin@safar.com`
