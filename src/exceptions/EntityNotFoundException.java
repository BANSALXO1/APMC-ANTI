package exceptions;

/**
 * Thrown when an entity (Farmer, Merchant, CropLot, Auction) is not found by its ID.
 */
public class EntityNotFoundException extends Exception {
    public EntityNotFoundException(String message) {
        super(message);
    }
}
