package exceptions;

/**
 * Thrown when an auction operation is invalid given the current auction state.
 */
public class InvalidAuctionStateException extends Exception {
    private static final long serialVersionUID = 1L;

    public InvalidAuctionStateException(String message) {
        super(message);
    }
}
