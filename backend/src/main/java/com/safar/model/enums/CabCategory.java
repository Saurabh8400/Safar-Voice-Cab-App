package com.safar.model.enums;

public enum CabCategory {
    AUTO(30.0, 11.0, 1.5, 3, "Auto Rickshaw"),
    MINI(50.0, 14.0, 2.0, 4, "Compact Hatchback"),
    SEDAN(70.0, 18.0, 2.5, 4, "Comfort Sedan"),
    SUV(100.0, 24.0, 3.0, 6, "Spacious SUV"),
    LUXURY(180.0, 38.0, 4.5, 4, "Executive Luxury");

    private final double baseFare;
    private final double perKmRate;
    private final double perMinRate;
    private final int defaultCapacity;
    private final String description;

    CabCategory(double baseFare, double perKmRate, double perMinRate, int defaultCapacity, String description) {
        this.baseFare = baseFare;
        this.perKmRate = perKmRate;
        this.perMinRate = perMinRate;
        this.defaultCapacity = defaultCapacity;
        this.description = description;
    }

    public double getBaseFare() { return baseFare; }
    public double getPerKmRate() { return perKmRate; }
    public double getPerMinRate() { return perMinRate; }
    public int getDefaultCapacity() { return defaultCapacity; }
    public String getDescription() { return description; }
}
