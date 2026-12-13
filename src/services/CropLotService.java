package services;

import enums.CropLotStatus;
import exceptions.EntityNotFoundException;
import exceptions.ValidationException;
import models.CropLot;
import models.Farmer;
import storage.DataStore;
import utils.IdGenerator;
import utils.InputValidator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Service layer for Crop Lot management in the APMC mandi system.
 * Handles lot registration (linked to existing farmer), search, filtering,
 * and CropLotStatus lifecycle enforcement.
 */
public class CropLotService {
    private final DataStore dataStore;

    public CropLotService(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    /**
     * Registers a new crop lot linked to an existing farmer.
     *
     * @param farmerId     ID of the farmer who owns this lot
     * @param cropName     name of the crop
     * @param quantity     quantity in quintals (must be positive)
     * @param qualityGrade quality grade (A, B, or C)
     * @param minimumBid   minimum acceptable bid in INR (must be positive)
     * @return the newly registered CropLot
     * @throws EntityNotFoundException if the farmer does not exist
     * @throws ValidationException     if inputs are invalid
     */
    public CropLot registerCropLot(String farmerId, String cropName, double quantity,
                                   String qualityGrade, String minimumBid)
            throws EntityNotFoundException, ValidationException {
        // Validate inputs first
        InputValidator.validateNotBlank(cropName, "Crop name");
        InputValidator.validatePositiveQuantity(quantity);
        InputValidator.validateQualityGrade(qualityGrade);
        InputValidator.validatePositivePrice(minimumBid, "Minimum bid");

        BigDecimal minBidDecimal = new BigDecimal(minimumBid.trim())
                .setScale(2, RoundingMode.HALF_UP);

        synchronized (dataStore) {
            // Verify farmer exists
            Farmer farmer = dataStore.getAllFarmers().get(farmerId);
            if (farmer == null) {
                throw new EntityNotFoundException("Farmer not found with ID: " + farmerId
                        + ". Cannot register a crop lot for a non-existent farmer.");
            }

            String lotId = IdGenerator.nextCropLotId();
            CropLot lot = new CropLot(lotId, farmerId.trim(), cropName.trim(),
                    quantity, qualityGrade.trim().toUpperCase(), minBidDecimal);
            dataStore.addCropLot(lot);
            return lot;
        }
    }

    /**
     * Retrieves a crop lot by ID.
     *
     * @param lotId the lot's ID
     * @return the CropLot
     * @throws EntityNotFoundException if no lot with the given ID exists
     */
    public CropLot getCropLotById(String lotId) throws EntityNotFoundException {
        synchronized (dataStore) {
            CropLot lot = dataStore.getAllCropLots().get(lotId);
            if (lot == null) {
                throw new EntityNotFoundException("Crop lot not found with ID: " + lotId);
            }
            return lot;
        }
    }

    /**
     * Returns all registered crop lots.
     */
    public List<CropLot> getAllCropLots() {
        synchronized (dataStore) {
            return new ArrayList<>(dataStore.getAllCropLots().values());
        }
    }

    /**
     * Returns all crop lots belonging to a specific farmer.
     *
     * @param farmerId the farmer's ID
     * @return list of crop lots for the farmer (may be empty)
     */
    public List<CropLot> getCropLotsByFarmer(String farmerId) {
        synchronized (dataStore) {
            List<CropLot> result = new ArrayList<>();
            for (CropLot lot : dataStore.getAllCropLots().values()) {
                if (lot.getFarmerId().equals(farmerId)) {
                    result.add(lot);
                }
            }
            return result;
        }
    }

    /**
     * Returns all crop lots with a specific status.
     *
     * @param status the CropLotStatus to filter by
     * @return list of matching crop lots
     */
    public List<CropLot> getCropLotsByStatus(CropLotStatus status) {
        synchronized (dataStore) {
            List<CropLot> result = new ArrayList<>();
            for (CropLot lot : dataStore.getAllCropLots().values()) {
                if (lot.getStatus() == status) {
                    result.add(lot);
                }
            }
            return result;
        }
    }
}
