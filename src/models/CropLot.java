package models;

import enums.CropLotStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Represents a crop lot registered by a farmer in the APMC mandi system.
 * Tracks crop details, quantity, quality grade, minimum bid price, and lifecycle status.
 */
public class CropLot {
    private String lotId;
    private String farmerId;
    private String cropName;
    private double quantity;        // in quintals
    private String qualityGrade;    // A, B, or C
    private BigDecimal minimumBid;  // INR — BigDecimal for exact currency math
    private CropLotStatus status;

    /**
     * Constructs a CropLot.
     *
     * @param lotId        unique lot ID (e.g., LOT1001)
     * @param farmerId     ID of the farmer who owns this lot
     * @param cropName     name of the crop
     * @param quantity     quantity in quintals (must be positive)
     * @param qualityGrade quality grade: A, B, or C
     * @param minimumBid   minimum acceptable bid in INR (BigDecimal)
     */
    public CropLot(String lotId, String farmerId, String cropName,
                   double quantity, String qualityGrade, BigDecimal minimumBid) {
        this.lotId = lotId;
        this.farmerId = farmerId;
        this.cropName = cropName;
        this.quantity = quantity;
        this.qualityGrade = qualityGrade;
        this.minimumBid = minimumBid;
        this.status = CropLotStatus.AVAILABLE;
    }

    // ── Getters ──────────────────────────────────────────────────────────

    public String getLotId() { return lotId; }
    public String getFarmerId() { return farmerId; }
    public String getCropName() { return cropName; }
    public double getQuantity() { return quantity; }
    public String getQualityGrade() { return qualityGrade; }
    public BigDecimal getMinimumBid() { return minimumBid; }
    public CropLotStatus getStatus() { return status; }

    // ── Setters ──────────────────────────────────────────────────────────

    public void setStatus(CropLotStatus status) { this.status = status; }
    public void setCropName(String cropName) { this.cropName = cropName; }
    public void setQuantity(double quantity) { this.quantity = quantity; }
    public void setQualityGrade(String qualityGrade) { this.qualityGrade = qualityGrade; }
    public void setMinimumBid(BigDecimal minimumBid) { this.minimumBid = minimumBid; }

    @Override
    public String toString() {
        return String.format("Lot %s | Crop: %s | Qty: %.2f qtl | Grade: %s | Min Bid: INR %s | Status: %s | Farmer: %s",
                lotId, cropName, quantity, qualityGrade, minimumBid.toPlainString(), status, farmerId);
    }

    /**
     * Serializes this CropLot to a pipe-delimited string for file persistence.
     */
    public String toFileString() {
        return lotId + "|" + farmerId + "|" + cropName + "|" + quantity + "|"
                + qualityGrade + "|" + minimumBid.toPlainString() + "|" + status.name();
    }

    /**
     * Deserializes a CropLot from a pipe-delimited string.
     */
    public static CropLot fromFileString(String line) {
        if (line == null || line.isBlank()) return null;
        String[] parts = line.split("\\|", -1);
        if (parts.length != 7) return null;
        try {
            CropLot lot = new CropLot(
                    parts[0].trim(),
                    parts[1].trim(),
                    parts[2].trim(),
                    Double.parseDouble(parts[3].trim()),
                    parts[4].trim(),
                    new BigDecimal(parts[5].trim()).setScale(2, RoundingMode.HALF_UP)
            );
            lot.setStatus(CropLotStatus.valueOf(parts[6].trim()));
            return lot;
        } catch (Exception e) {
            return null;
        }
    }
}
