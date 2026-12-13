package exceptions;

/**
 * Thrown when an entity (Farmer, Merchant, CropLot, Auction) is not found by its ID.
 */
public class EntityNotFoundException extends Exception {
    private static final long serialVersionUID = 1L;

    public EntityNotFoundException(String message) {
        super(message);
    }
}
