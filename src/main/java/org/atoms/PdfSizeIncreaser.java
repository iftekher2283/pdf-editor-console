package org.atoms;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Locale;

public class PdfSizeIncreaser {

    // Change these values as needed
    private static final Path INPUT_PDF = Path.of("/home/mahmud/Office/Personal/Docs/Sajon/Invitation_Letter.pdf");
    private static final Path OUTPUT_PDF = Path.of("/home/mahmud/Office/Personal/Docs/Sajon/Invitation_Letter_R.pdf");

    // Examples: "500KB", "1MB", "1.5MB", "10MB"
    private static final String MIN_FILE_SIZE = "12KB";
    private static final String MAX_FILE_SIZE = "20KB";

    public static void main(String[] args) throws Exception {
        Path input = INPUT_PDF;
        Path output = OUTPUT_PDF;
        long minBytes = parseSizeToBytes(MIN_FILE_SIZE);
        long maxBytes = parseSizeToBytes(MAX_FILE_SIZE);

        // Optional command-line usage:
        // java PdfSizeIncreaser input.pdf output.pdf 2MB 3MB
        if (args.length == 4) {
            input = Path.of(args[0]);
            output = Path.of(args[1]);
            minBytes = parseSizeToBytes(args[2]);
            maxBytes = parseSizeToBytes(args[3]);
        }

        increasePdfSize(input, output, minBytes, maxBytes);
    }

    private static void increasePdfSize(
            Path input,
            Path output,
            long minBytes,
            long maxBytes
    ) throws Exception {

        if (!Files.exists(input)) {
            throw new IllegalArgumentException("Input file not found: " + input);
        }

        if (input.toAbsolutePath().equals(output.toAbsolutePath())) {
            throw new IllegalArgumentException("Input and output file must be different.");
        }

        if (minBytes <= 0 || maxBytes <= 0) {
            throw new IllegalArgumentException("Minimum and maximum size must be greater than zero.");
        }

        if (minBytes > maxBytes) {
            throw new IllegalArgumentException("Minimum size cannot be greater than maximum size.");
        }

        long currentSize = Files.size(input);

        if (currentSize > maxBytes) {
            throw new IllegalArgumentException(
                    "Input PDF is already bigger than maximum size. " +
                            "Current size: " + formatBytes(currentSize) +
                            ", Maximum size: " + formatBytes(maxBytes) +
                            ". Use the PDF shrinker first."
            );
        }

        if (currentSize >= minBytes) {
            Files.copy(input, output, StandardCopyOption.REPLACE_EXISTING);

            System.out.println("Input PDF is already within the preferred size range.");
            System.out.println("Current size: " + formatBytes(currentSize));
            System.out.println("Output: " + output);
            return;
        }

        long bytesToAdd = minBytes - currentSize;

        if (currentSize + bytesToAdd > maxBytes) {
            throw new IllegalStateException("Cannot increase PDF size within the given maximum limit.");
        }

        byte[] originalPdf = Files.readAllBytes(input);
        byte[] increasedPdf = addPaddingBeforeStartXref(originalPdf, bytesToAdd);

        Files.write(output, increasedPdf);

        long finalSize = Files.size(output);

        if (finalSize < minBytes || finalSize > maxBytes) {
            throw new IllegalStateException(
                    "Final PDF size is outside the expected range. " +
                            "Final size: " + formatBytes(finalSize)
            );
        }

        System.out.println("PDF size increased successfully.");
        System.out.println("Original size: " + formatBytes(currentSize));
        System.out.println("Final size: " + formatBytes(finalSize));
        System.out.println("Minimum size: " + formatBytes(minBytes));
        System.out.println("Maximum size: " + formatBytes(maxBytes));
        System.out.println("Output: " + output);
    }

    private static byte[] addPaddingBeforeStartXref(byte[] originalPdf, long bytesToAdd) throws Exception {
        byte[] marker = "startxref".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        int startXrefIndex = lastIndexOf(originalPdf, marker);

        if (startXrefIndex < 0) {
            throw new IllegalArgumentException("Invalid PDF: 'startxref' section not found.");
        }

        if (bytesToAdd > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Padding size is too large for this simple implementation.");
        }

        byte[] padding = createWhitespacePadding((int) bytesToAdd);

        ByteArrayOutputStream output = new ByteArrayOutputStream(originalPdf.length + padding.length);

        output.write(originalPdf, 0, startXrefIndex);
        output.write(padding);
        output.write(originalPdf, startXrefIndex, originalPdf.length - startXrefIndex);

        return output.toByteArray();
    }

    private static byte[] createWhitespacePadding(int size) {
        byte[] padding = new byte[size];

        /*
         * Space character is harmless PDF whitespace.
         * We insert it before the final startxref section.
         * This changes file size but does not change visible PDF content.
         */
        Arrays.fill(padding, (byte) ' ');

        return padding;
    }

    private static int lastIndexOf(byte[] source, byte[] target) {
        for (int i = source.length - target.length; i >= 0; i--) {
            boolean found = true;

            for (int j = 0; j < target.length; j++) {
                if (source[i + j] != target[j]) {
                    found = false;
                    break;
                }
            }

            if (found) {
                return i;
            }
        }

        return -1;
    }

    private static long parseSizeToBytes(String size) {
        String value = size.trim().toUpperCase(Locale.ROOT);

        if (value.endsWith("KB")) {
            return parseDecimalNumber(value.replace("KB", "")) * 1024L;
        }

        if (value.endsWith("MB")) {
            return parseDecimalNumber(value.replace("MB", "")) * 1024L * 1024L;
        }

        if (value.endsWith("GB")) {
            return parseDecimalNumber(value.replace("GB", "")) * 1024L * 1024L * 1024L;
        }

        return Math.round(Double.parseDouble(value));
    }

    private static long parseDecimalNumber(String value) {
        return Math.round(Double.parseDouble(value.trim()));
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " bytes";
        }

        double kb = bytes / 1024.0;

        if (kb < 1024) {
            return String.format(Locale.ROOT, "%.2f KB", kb);
        }

        double mb = kb / 1024.0;

        if (mb < 1024) {
            return String.format(Locale.ROOT, "%.2f MB", mb);
        }

        double gb = mb / 1024.0;

        return String.format(Locale.ROOT, "%.2f GB", gb);
    }
}