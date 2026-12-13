package exceptions;

/**
 * Thrown when a bid violates auction bidding rules.
 */
public class InvalidBidException extends Exception {
    private static final long serialVersionUID = 1L;

    public InvalidBidException(String message) {
        super(message);
    }
}
