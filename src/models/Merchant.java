package models;

/**
 * Represents a Merchant in the APMC mandi system.
 * Extends the abstract Person class — demonstrates inheritance and polymorphism.
 */
public class Merchant extends Person {
    private String businessName;

    /**
     * Constructs a Merchant.
     *
     * @param id           unique merchant ID (e.g., M101)
     * @param name         merchant's full name
     * @param phone        10-digit phone number
     * @param businessName name of the merchant's business
     */
    public Merchant(String id, String name, String phone, String businessName) {
        super(id, name, phone);
        this.businessName = businessName;
    }

    public String getBusinessName() {
        return businessName;
    }

    public void setBusinessName(String businessName) {
        this.businessName = businessName;
    }

    /**
     * Polymorphic override — returns "Merchant".
     */
    @Override
    public String getRole() {
        return "Merchant";
    }

    /**
     * Polymorphic override — includes business name in the summary.
     */
    @Override
    public String getSummary() {
        return String.format("Merchant %s (%s), Business: %s, Phone: %s",
                getId(), getName(), businessName, getPhone());
    }

    /**
     * Serializes this Merchant to a pipe-delimited string for file persistence.
     *
     * @return pipe-delimited representation: id|name|phone|businessName
     */
    public String toFileString() {
        return getId() + "|" + getName() + "|" + getPhone() + "|" + businessName;
    }

    /**
     * Deserializes a Merchant from a pipe-delimited string.
     *
     * @param line pipe-delimited string: id|name|phone|businessName
     * @return Merchant instance, or null if the line is malformed
     */
    public static Merchant fromFileString(String line) {
        if (line == null || line.isBlank()) return null;
        String[] parts = line.split("\\|", -1);
        if (parts.length != 4) return null;
        String id = parts[0].trim();
        String name = parts[1].trim();
        String phone = parts[2].trim();
        String business = parts[3].trim();
        if (id.isEmpty() || name.isEmpty() || !phone.matches("\\d{10}") || business.isEmpty()) {
            return null;
        }
        return new Merchant(id, name, phone, business);
    }
}
