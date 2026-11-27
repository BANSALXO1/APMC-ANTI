package exceptions;

/**
 * Thrown when an auction operation is invalid given the current auction state.
 */
public class InvalidAuctionStateException extends Exception {
    public InvalidAuctionStateException(String message) {
        super(message);
    }
}
