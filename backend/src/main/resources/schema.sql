-- Safar Cab Booking Platform - MySQL 8 Schema

CREATE DATABASE IF NOT EXISTS safar_db;
USE safar_db;

CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(120) NOT NULL UNIQUE,
    phone VARCHAR(20) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    wallet_balance DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    avatar_color VARCHAR(20) DEFAULT '#10b981',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS driver_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    license_number VARCHAR(50) NOT NULL UNIQUE,
    online BOOLEAN NOT NULL DEFAULT FALSE,
    current_lat DOUBLE NOT NULL DEFAULT 12.9716,
    current_lng DOUBLE NOT NULL DEFAULT 77.5946,
    average_rating DOUBLE NOT NULL DEFAULT 5.0,
    total_rides INT NOT NULL DEFAULT 0,
    total_earnings DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    CONSTRAINT fk_driver_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS cabs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    plate_number VARCHAR(30) NOT NULL UNIQUE,
    make VARCHAR(50) NOT NULL,
    model VARCHAR(50) NOT NULL,
    color VARCHAR(30) NOT NULL,
    category VARCHAR(20) NOT NULL,
    capacity INT NOT NULL DEFAULT 4,
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    current_lat DOUBLE NOT NULL DEFAULT 12.9716,
    current_lng DOUBLE NOT NULL DEFAULT 77.5946,
    driver_id BIGINT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_cab_driver FOREIGN KEY (driver_id) REFERENCES driver_profiles(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS promo_codes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    discount_percent INT NOT NULL,
    max_discount DECIMAL(10, 2) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    description VARCHAR(200)
);

CREATE TABLE IF NOT EXISTS rides (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    driver_id BIGINT NULL,
    cab_id BIGINT NULL,
    cab_category VARCHAR(20) NOT NULL,
    pickup_address VARCHAR(255) NOT NULL,
    pickup_lat DOUBLE NOT NULL,
    pickup_lng DOUBLE NOT NULL,
    drop_address VARCHAR(255) NOT NULL,
    drop_lat DOUBLE NOT NULL,
    drop_lng DOUBLE NOT NULL,
    distance_km DOUBLE NOT NULL,
    estimated_duration_min INT NOT NULL,
    estimated_fare DECIMAL(10, 2) NOT NULL,
    discount_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    final_fare DECIMAL(10, 2) NOT NULL,
    promo_code VARCHAR(30) NULL,
    ride_otp VARCHAR(6) NOT NULL,
    status VARCHAR(30) NOT NULL,
    payment_method VARCHAR(20) NOT NULL,
    payment_status VARCHAR(20) NOT NULL,
    cancellation_reason VARCHAR(255) NULL,
    rating INT NULL,
    feedback VARCHAR(500) NULL,
    requested_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMP NULL,
    completed_at TIMESTAMP NULL,
    CONSTRAINT fk_ride_customer FOREIGN KEY (customer_id) REFERENCES users(id),
    CONSTRAINT fk_ride_driver FOREIGN KEY (driver_id) REFERENCES driver_profiles(id),
    CONSTRAINT fk_ride_cab FOREIGN KEY (cab_id) REFERENCES cabs(id)
);

CREATE TABLE IF NOT EXISTS payments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ride_id BIGINT NULL,
    user_id BIGINT NOT NULL,
    amount DECIMAL(10, 2) NOT NULL,
    method VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    gateway_order_id VARCHAR(80) NOT NULL UNIQUE,
    gateway_payment_id VARCHAR(80) NULL,
    gateway_signature VARCHAR(120) NULL,
    purpose VARCHAR(40) NOT NULL,
    failure_reason VARCHAR(255) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_payment_ride FOREIGN KEY (ride_id) REFERENCES rides(id),
    CONSTRAINT fk_payment_user FOREIGN KEY (user_id) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS wallet_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    amount DECIMAL(10, 2) NOT NULL,
    type VARCHAR(10) NOT NULL,
    description VARCHAR(255) NOT NULL,
    reference_id VARCHAR(80) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_wallet_user FOREIGN KEY (user_id) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS location_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ride_id BIGINT NOT NULL,
    driver_id BIGINT NOT NULL,
    lat DOUBLE NOT NULL,
    lng DOUBLE NOT NULL,
    heading DOUBLE DEFAULT 0,
    recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_loc_ride FOREIGN KEY (ride_id) REFERENCES rides(id) ON DELETE CASCADE
);
