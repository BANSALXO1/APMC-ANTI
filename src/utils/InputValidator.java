package utils;

import exceptions.ValidationException;
import java.math.BigDecimal;

/**
 * Centralized input validation for the APMC mandi system.
 * Rejects blank fields, invalid phone numbers, non-positive quantities/prices,
 * invalid quality grades, and pipe/newline characters in input.
 */
public class InputValidator {

    /**
     * Validates that a string is not null, not blank, and does not contain
     * pipe delimiters or newline characters (which would corrupt file storage).
     *
     * @param value     the string to validate
     * @param fieldName the human-readable name of the field (for error messages)
     * @throws ValidationException if validation fails
     */
    public static void validateNotBlank(String value, String fieldName) throws ValidationException {
        if (value == null || value.trim().isEmpty()) {
            throw new ValidationException(fieldName + " cannot be blank.");
        }
        if (value.contains("|")) {
            throw new ValidationException(fieldName + " cannot contain the pipe character '|'.");
        }
        if (value.contains("\r") || value.contains("\n")) {
            throw new ValidationException(fieldName + " cannot contain newline characters.");
        }
    }

    /**
     * Validates a 10-digit Indian phone number.
     *
     * @param phone the phone number string
     * @throws ValidationException if phone is not exactly 10 digits
     */
    public static void validatePhone(String phone) throws ValidationException {
        validateNotBlank(phone, "Phone number");
        String trimmed = phone.trim();
        if (!trimmed.matches("\\d{10}")) {
            throw new ValidationException("Phone number must be exactly 10 digits. Got: " + trimmed);
        }
    }

    /**
     * Validates that a quantity is positive.
     *
     * @param quantity the quantity value
     * @throws ValidationException if quantity is zero or negative
     */
    public static void validatePositiveQuantity(double quantity) throws ValidationException {
        if (Double.isNaN(quantity) || Double.isInfinite(quantity) || quantity <= 0) {
            throw new ValidationException("Quantity must be a finite positive number. Got: " + quantity);
        }
    }

    /**
     * Validates that a price/amount string represents a positive number.
     * Uses BigDecimal for exact decimal validation.
     *
     * @param priceStr  the price string to validate
     * @param fieldName the name of the field
     * @throws ValidationException if the price is not a valid positive number
     */
    public static void validatePositivePrice(String priceStr, String fieldName) throws ValidationException {
        validateNotBlank(priceStr, fieldName);
        try {
            BigDecimal val = new BigDecimal(priceStr.trim());
            if (val.compareTo(BigDecimal.ZERO) <= 0) {
                throw new ValidationException(fieldName + " must be positive. Got: " + priceStr);
            }
        } catch (NumberFormatException e) {
            throw new ValidationException(fieldName + " must be a valid number. Got: " + priceStr);
        }
    }

    /**
     * Validates that the quality grade is one of A, B, or C.
     *
     * @param grade the quality grade string
     * @throws ValidationException if grade is not A, B, or C
     */
    public static void validateQualityGrade(String grade) throws ValidationException {
        validateNotBlank(grade, "Quality grade");
        String trimmed = grade.trim().toUpperCase();
        if (!trimmed.equals("A") && !trimmed.equals("B") && !trimmed.equals("C")) {
            throw new ValidationException("Quality grade must be A, B, or C. Got: " + grade);
        }
    }

    /**
     * Parses a string to a positive double, throwing ValidationException on failure.
     *
     * @param input     the input string
     * @param fieldName the name of the field
     * @return the parsed positive double
     * @throws ValidationException if input is not a valid positive number
     */
    public static double parsePositiveDouble(String input, String fieldName) throws ValidationException {
        if (input == null || input.trim().isEmpty()) {
            throw new ValidationException(fieldName + " cannot be blank.");
        }
        try {
            double val = Double.parseDouble(input.trim());
            if (Double.isNaN(val) || Double.isInfinite(val) || val <= 0) {
                throw new ValidationException(fieldName + " must be a finite positive number. Got: " + input);
            }
            return val;
        } catch (NumberFormatException e) {
            throw new ValidationException(fieldName + " must be a valid number. Got: " + input);
        }
    }

    /**
     * Parses a string to an integer, throwing ValidationException on failure.
     *
     * @param input     the input string
     * @param fieldName the name of the field
     * @return the parsed integer
     * @throws ValidationException if input is not a valid integer
     */
    public static int parseInteger(String input, String fieldName) throws ValidationException {
        if (input == null || input.trim().isEmpty()) {
            throw new ValidationException(fieldName + " cannot be blank.");
        }
        try {
            return Integer.parseInt(input.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException(fieldName + " must be a valid integer. Got: " + input);
        }
    }
}
