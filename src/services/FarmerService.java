package services;

import exceptions.EntityNotFoundException;
import exceptions.ValidationException;
import models.Farmer;
import storage.DataStore;
import utils.IdGenerator;
import utils.InputValidator;

import java.util.ArrayList;
import java.util.List;

/**
 * Service layer for Farmer management in the APMC mandi system.
 * Handles registration, search, update, and duplicate phone prevention.
 */
public class FarmerService {
    private final DataStore dataStore;

    public FarmerService(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    /**
     * Registers a new farmer after validation.
     * Prevents duplicate phone numbers across all farmers.
     *
     * @param name    farmer's full name
     * @param phone   10-digit phone number
     * @param village farmer's village
     * @return the newly registered Farmer
     * @throws ValidationException if inputs are invalid or phone is duplicate
     */
    public Farmer registerFarmer(String name, String phone, String village) throws ValidationException {
        InputValidator.validateNotBlank(name, "Farmer name");
        InputValidator.validatePhone(phone);
        InputValidator.validateNotBlank(village, "Village");

        // Check for duplicate phone numbers and register atomically
        synchronized (dataStore) {
            for (Farmer f : dataStore.getAllFarmers().values()) {
                if (f.getPhone().equals(phone.trim())) {
                    throw new ValidationException("Phone number " + phone + " is already registered to Farmer " + f.getId() + " (" + f.getName() + ").");
                }
            }

            String id = IdGenerator.nextFarmerId();
            Farmer farmer = new Farmer(id, name.trim(), phone.trim(), village.trim());
            dataStore.addFarmer(farmer);
            return farmer;
        }
    }

    /**
     * Retrieves a farmer by ID.
     *
     * @param farmerId the farmer's ID
     * @return the Farmer
     * @throws EntityNotFoundException if no farmer with the given ID exists
     */
    public Farmer getFarmerById(String farmerId) throws EntityNotFoundException {
        synchronized (dataStore) {
            Farmer farmer = dataStore.getAllFarmers().get(farmerId);
            if (farmer == null) {
                throw new EntityNotFoundException("Farmer not found with ID: " + farmerId);
            }
            return farmer;
        }
    }

    /**
     * Returns all registered farmers as a list.
     */
    public List<Farmer> getAllFarmers() {
        synchronized (dataStore) {
            return new ArrayList<>(dataStore.getAllFarmers().values());
        }
    }

    /**
     * Updates a farmer's details. Only non-blank fields are updated.
     * Validates phone uniqueness if phone is being changed.
     *
     * @param farmerId    the farmer's ID
     * @param newName     new name (blank to keep current)
     * @param newPhone    new phone (blank to keep current)
     * @param newVillage  new village (blank to keep current)
     * @return the updated Farmer
     * @throws EntityNotFoundException if farmer is not found
     * @throws ValidationException     if new values are invalid
     */
    public Farmer updateFarmer(String farmerId, String newName, String newPhone, String newVillage)
            throws EntityNotFoundException, ValidationException {
        synchronized (dataStore) {
            Farmer farmer = getFarmerById(farmerId);

            if (newName != null && !newName.trim().isEmpty()) {
                InputValidator.validateNotBlank(newName, "Farmer name");
                farmer.setName(newName.trim());
            }
            if (newPhone != null && !newPhone.trim().isEmpty()) {
                InputValidator.validatePhone(newPhone);
                String trimmedPhone = newPhone.trim();
                // Check duplicate phone (excluding this farmer)
                for (Farmer f : dataStore.getAllFarmers().values()) {
                    if (!f.getId().equals(farmerId) && f.getPhone().equals(trimmedPhone)) {
                        throw new ValidationException("Phone number " + trimmedPhone
                                + " is already registered to Farmer " + f.getId() + " (" + f.getName() + ").");
                    }
                }
                farmer.setPhone(trimmedPhone);
            }
            if (newVillage != null && !newVillage.trim().isEmpty()) {
                InputValidator.validateNotBlank(newVillage, "Village");
                farmer.setVillage(newVillage.trim());
            }

            dataStore.markDirty();
            return farmer;
        }
    }
}
