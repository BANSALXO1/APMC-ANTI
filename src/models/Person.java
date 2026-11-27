package models;

/**
 * Abstract base class for all persons in the APMC mandi system.
 * Demonstrates OOP abstraction and polymorphism.
 * Farmer and Merchant extend this class and provide role-specific behavior.
 */
public abstract class Person {
    private String id;
    private String name;
    private String phone;

    /**
     * Constructs a Person with the given ID, name, and phone number.
     *
     * @param id    unique identifier (e.g., F101, M101)
     * @param name  full name of the person
     * @param phone 10-digit phone number
     */
    public Person(String id, String name, String phone) {
        this.id = id;
        this.name = name;
        this.phone = phone;
    }

    // ── Getters ──────────────────────────────────────────────────────────

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    // ── Setters ──────────────────────────────────────────────────────────

    public void setName(String name) {
        this.name = name;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    // ── Abstract polymorphic methods ─────────────────────────────────────

    /**
     * Returns the role of this person (e.g., "Farmer", "Merchant").
     * Demonstrates runtime polymorphism — subclasses provide their own implementation.
     */
    public abstract String getRole();

    /**
     * Returns a formatted summary string for display.
     * Demonstrates runtime polymorphism — subclasses include role-specific fields.
     */
    public abstract String getSummary();

    @Override
    public String toString() {
        return String.format("[%s] %s | %s | Phone: %s", getRole(), id, name, phone);
    }
}
