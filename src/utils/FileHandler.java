package utils;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Handles pipe-delimited UTF-8 file I/O for the APMC mandi system.
 *
 * Key design:
 *   - Atomic writes: writes to .tmp first, then moves/replaces the target file.
 *     Uses a safe fallback for Windows/OneDrive file locking.
 *   - Handles missing, empty, or malformed files gracefully on startup.
 *   - Logs clear warnings for skipped bad lines without crashing.
 */
public class FileHandler {

    /**
     * Reads all non-blank lines from a pipe-delimited UTF-8 file.
     * Returns an empty list if the file does not exist or is empty.
     * Logs warnings for I/O errors but never throws/crashes.
     *
     * @param filePath path to the data file
     * @return list of non-blank lines
     */
    public static List<String> readLines(String filePath) {
        List<String> lines = new ArrayList<>();
        Path path = Paths.get(filePath);
        if (!Files.exists(path)) {
            return lines;
        }
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) {
                    lines.add(trimmed);
                }
            }
        } catch (IOException e) {
            System.err.println("[WARNING] Failed to read file: " + filePath + " — " + e.getMessage());
        }
        return lines;
    }

    /**
     * Writes all lines to a pipe-delimited UTF-8 file using atomic write strategy.
     * Writes to a .tmp file first, then atomically replaces the target.
     * Falls back to direct overwrite if atomic move fails (Windows/OneDrive locking).
     *
     * @param filePath path to the target data file
     * @param lines    lines to write
     */
    public static void writeLines(String filePath, List<String> lines) {
        Path targetPath = Paths.get(filePath);
        Path tmpPath = Paths.get(filePath + ".tmp");

        try {
            // Ensure parent directory exists
            Path parent = targetPath.getParent();
            if (parent != null && !Files.exists(parent)) {
                Files.createDirectories(parent);
            }

            // Write to .tmp file
            try (BufferedWriter writer = Files.newBufferedWriter(tmpPath, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                for (String line : lines) {
                    writer.write(line);
                    writer.newLine();
                }
            }

            // Atomic move: replace target with .tmp
            try {
                Files.move(tmpPath, targetPath, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                // Fallback: non-atomic replace (Windows/OneDrive file locking)
                try {
                    Files.move(tmpPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e2) {
                    // Final fallback: copy content and delete .tmp
                    Files.copy(tmpPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
                    try { Files.deleteIfExists(tmpPath); } catch (IOException ignored) {}
                }
            }
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to write file: " + filePath + " — " + e.getMessage());
        }
    }

    /**
     * Ensures a data directory exists. Creates it if necessary.
     *
     * @param dirPath path to the directory
     */
    public static void ensureDirectory(String dirPath) {
        try {
            Files.createDirectories(Paths.get(dirPath));
        } catch (IOException e) {
            System.err.println("[WARNING] Failed to create directory: " + dirPath + " — " + e.getMessage());
        }
    }
}
