package services;

import exceptions.EntityNotFoundException;
import exceptions.ValidationException;
import models.Merchant;
import storage.DataStore;
import utils.IdGenerator;
import utils.InputValidator;

import java.util.ArrayList;
import java.util.List;

/**
 * Service layer for Merchant management in the APMC mandi system.
 * Handles registration, search, update, and duplicate phone prevention.
 */
public class MerchantService {
    private final DataStore dataStore;

    public MerchantService(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    /**
     * Registers a new merchant after validation.
     * Prevents duplicate phone numbers across all merchants.
     *
     * @param name         merchant's full name
     * @param phone        10-digit phone number
     * @param businessName name of the merchant's business
     * @return the newly registered Merchant
     * @throws ValidationException if inputs are invalid or phone is duplicate
     */
    public Merchant registerMerchant(String name, String phone, String businessName) throws ValidationException {
        InputValidator.validateNotBlank(name, "Merchant name");
        InputValidator.validatePhone(phone);
        InputValidator.validateNotBlank(businessName, "Business name");

        // Check for duplicate phone numbers and register atomically
        synchronized (dataStore) {
            for (Merchant m : dataStore.getAllMerchants().values()) {
                if (m.getPhone().equals(phone.trim())) {
                    throw new ValidationException("Phone number " + phone + " is already registered to Merchant "
                            + m.getId() + " (" + m.getName() + ").");
                }
            }

            String id = IdGenerator.nextMerchantId();
            Merchant merchant = new Merchant(id, name.trim(), phone.trim(), businessName.trim());
            dataStore.addMerchant(merchant);
            return merchant;
        }
    }

    /**
     * Retrieves a merchant by ID.
     *
     * @param merchantId the merchant's ID
     * @return the Merchant
     * @throws EntityNotFoundException if no merchant with the given ID exists
     */
    public Merchant getMerchantById(String merchantId) throws EntityNotFoundException {
        synchronized (dataStore) {
            Merchant merchant = dataStore.getAllMerchants().get(merchantId);
            if (merchant == null) {
                throw new EntityNotFoundException("Merchant not found with ID: " + merchantId);
            }
            return merchant;
        }
    }

    /**
     * Returns all registered merchants as a list.
     */
    public List<Merchant> getAllMerchants() {
        synchronized (dataStore) {
            return new ArrayList<>(dataStore.getAllMerchants().values());
        }
    }

    /**
     * Updates a merchant's details. Only non-blank fields are updated.
     * Validates phone uniqueness if phone is being changed.
     *
     * @param merchantId      the merchant's ID
     * @param newName         new name (blank to keep current)
     * @param newPhone        new phone (blank to keep current)
     * @param newBusinessName new business name (blank to keep current)
     * @return the updated Merchant
     * @throws EntityNotFoundException if merchant is not found
     * @throws ValidationException     if new values are invalid
     */
    public Merchant updateMerchant(String merchantId, String newName, String newPhone, String newBusinessName)
            throws EntityNotFoundException, ValidationException {
        synchronized (dataStore) {
            Merchant merchant = getMerchantById(merchantId);

            if (newName != null && !newName.trim().isEmpty()) {
                InputValidator.validateNotBlank(newName, "Merchant name");
                merchant.setName(newName.trim());
            }
            if (newPhone != null && !newPhone.trim().isEmpty()) {
                InputValidator.validatePhone(newPhone);
                String trimmedPhone = newPhone.trim();
                // Check duplicate phone (excluding this merchant)
                for (Merchant m : dataStore.getAllMerchants().values()) {
                    if (!m.getId().equals(merchantId) && m.getPhone().equals(trimmedPhone)) {
                        throw new ValidationException("Phone number " + trimmedPhone
                                + " is already registered to Merchant " + m.getId() + " (" + m.getName() + ").");
                    }
                }
                merchant.setPhone(trimmedPhone);
            }
            if (newBusinessName != null && !newBusinessName.trim().isEmpty()) {
                InputValidator.validateNotBlank(newBusinessName, "Business name");
                merchant.setBusinessName(newBusinessName.trim());
            }

            dataStore.markDirty();
            return merchant;
        }
    }
}
