package exceptions;

/**
 * Thrown when a bid violates auction bidding rules.
 */
public class InvalidBidException extends Exception {
    public InvalidBidException(String message) {
        super(message);
    }
}
