package models;

/**
 * Represents a Farmer in the APMC mandi system.
 * Extends the abstract Person class — demonstrates inheritance and polymorphism.
 */
public class Farmer extends Person {
    private String village;

    /**
     * Constructs a Farmer.
     *
     * @param id      unique farmer ID (e.g., F101)
     * @param name    farmer's full name
     * @param phone   10-digit phone number
     * @param village farmer's village name
     */
    public Farmer(String id, String name, String phone, String village) {
        super(id, name, phone);
        this.village = village;
    }

    public String getVillage() {
        return village;
    }

    public void setVillage(String village) {
        this.village = village;
    }

    /**
     * Polymorphic override — returns "Farmer".
     */
    @Override
    public String getRole() {
        return "Farmer";
    }

    /**
     * Polymorphic override — includes village in the summary.
     */
    @Override
    public String getSummary() {
        return String.format("Farmer %s (%s) from %s, Phone: %s",
                getId(), getName(), village, getPhone());
    }

    /**
     * Serializes this Farmer to a pipe-delimited string for file persistence.
     *
     * @return pipe-delimited representation: id|name|phone|village
     */
    public String toFileString() {
        return getId() + "|" + getName() + "|" + getPhone() + "|" + village;
    }

    /**
     * Deserializes a Farmer from a pipe-delimited string.
     *
     * @param line pipe-delimited string: id|name|phone|village
     * @return Farmer instance, or null if the line is malformed
     */
    public static Farmer fromFileString(String line) {
        if (line == null || line.isBlank()) return null;
        String[] parts = line.split("\\|", -1);
        if (parts.length != 4) return null;
        String id = parts[0].trim();
        String name = parts[1].trim();
        String phone = parts[2].trim();
        String village = parts[3].trim();
        if (id.isEmpty() || name.isEmpty() || !phone.matches("\\d{10}") || village.isEmpty()) {
            return null;
        }
        return new Farmer(id, name, phone, village);
    }
}
