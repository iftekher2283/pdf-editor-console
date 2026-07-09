package org.atoms;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

public class PdfShrink {

    // Change these values as needed
    private static final Path INPUT_PDF = Path.of("/home/mahmud/Office/Personal/Docs/Sajon/Visa/Padma Saha - Passport .pdf");
    private static final Path OUTPUT_PDF = Path.of("/home/mahmud/Office/Personal/Docs/Sajon/Padma_Saha_Passport_R.pdf");

    // You can write: "500KB", "2MB", "10MB"
    private static final String MAX_FILE_SIZE = "450KB";

    public static void main(String[] args) throws Exception {
        Path input = INPUT_PDF;
        Path output = OUTPUT_PDF;
        long maxBytes = parseSizeToBytes(MAX_FILE_SIZE);

        // Optional command-line usage:
        // java StrictPdfShrinker input.pdf output.pdf 500KB
        if (args.length == 3) {
            input = Path.of(args[0]);
            output = Path.of(args[1]);
            maxBytes = parseSizeToBytes(args[2]);
        }

        shrinkPdfStrictly(input, output, maxBytes);
    }

    private static void shrinkPdfStrictly(Path input, Path output, long maxBytes) throws Exception {
        if (!Files.exists(input)) {
            throw new IllegalArgumentException("Input file not found: " + input);
        }

        if (input.toAbsolutePath().equals(output.toAbsolutePath())) {
            throw new IllegalArgumentException("Input and output file must be different.");
        }

        long originalSize = Files.size(input);

        if (originalSize <= maxBytes) {
            Files.copy(input, output, StandardCopyOption.REPLACE_EXISTING);
            System.out.println("Input PDF is already within target size.");
            System.out.println("Output: " + output);
            return;
        }

        /*
         * Higher DPI = better quality + bigger file.
         * Lower DPI = worse quality + smaller file.
         *
         * This list goes very low to force the file size.
         */
        int[] dpiValues = {
                150, 130, 110, 100, 90, 80, 70, 60, 50,
                40, 35, 30, 25, 20, 15, 12, 10, 8, 6, 5, 4, 3, 2, 1
        };

        /*
         * Higher quality = better image + bigger file.
         * Lower quality = worse image + smaller file.
         */
        float[] jpegQualities = {
                0.85f, 0.75f, 0.65f, 0.55f, 0.45f,
                0.35f, 0.25f, 0.18f, 0.12f, 0.08f, 0.05f, 0.03f, 0.01f
        };

        Path bestFile = null;
        long bestSize = Long.MAX_VALUE;

        for (int dpi : dpiValues) {
            for (float quality : jpegQualities) {
                Path tempOutput = Files.createTempFile("strict-pdf-shrink-", ".pdf");

                try {
                    rebuildPdfAsCompressedImages(input.toFile(), tempOutput.toFile(), dpi, quality);

                    long currentSize = Files.size(tempOutput);

                    System.out.println(
                            "Tried DPI=" + dpi +
                                    ", JPEG quality=" + quality +
                                    ", size=" + formatBytes(currentSize)
                    );

                    if (currentSize < bestSize) {
                        if (bestFile != null) {
                            Files.deleteIfExists(bestFile);
                        }

                        bestFile = tempOutput;
                        bestSize = currentSize;
                    } else {
                        Files.deleteIfExists(tempOutput);
                    }

                    if (currentSize <= maxBytes) {
                        Files.copy(bestFile, output, StandardCopyOption.REPLACE_EXISTING);
                        Files.deleteIfExists(bestFile);

                        System.out.println();
                        System.out.println("Compression successful.");
                        System.out.println("Original size: " + formatBytes(originalSize));
                        System.out.println("Final size: " + formatBytes(currentSize));
                        System.out.println("Target size: " + formatBytes(maxBytes));
                        System.out.println("Output: " + output);
                        return;
                    }

                } catch (Exception e) {
                    Files.deleteIfExists(tempOutput);
                    System.out.println("Skipped DPI=" + dpi + ", quality=" + quality + " because: " + e.getMessage());
                }
            }
        }

        /*
         * At this point, even 1 DPI and 0.01 JPEG quality could not reach the target.
         * That means the requested size is smaller than the practical PDF overhead.
         */
        if (bestFile != null) {
            Files.copy(bestFile, output, StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(bestFile);
        }

        throw new IllegalStateException(
                "Could not reach target size without making the PDF smaller than practical PDF overhead. " +
                        "Best size: " + formatBytes(bestSize) +
                        ", Target size: " + formatBytes(maxBytes) +
                        ". Output saved with best possible size: " + output
        );
    }

    private static void rebuildPdfAsCompressedImages(
            File inputPdf,
            File outputPdf,
            int dpi,
            float jpegQuality
    ) throws Exception {

        try (
                PDDocument sourceDocument = Loader.loadPDF(inputPdf);
                PDDocument outputDocument = new PDDocument()
        ) {
            PDFRenderer renderer = new PDFRenderer(sourceDocument);

            for (int pageIndex = 0; pageIndex < sourceDocument.getNumberOfPages(); pageIndex++) {
                PDPage sourcePage = sourceDocument.getPage(pageIndex);
                PDRectangle mediaBox = sourcePage.getMediaBox();

                BufferedImage renderedPage = renderer.renderImageWithDPI(
                        pageIndex,
                        dpi,
                        ImageType.RGB
                );

                PDPage newPage = new PDPage(mediaBox);
                outputDocument.addPage(newPage);

                PDImageXObject pageImage = JPEGFactory.createFromImage(
                        outputDocument,
                        renderedPage,
                        jpegQuality
                );

                try (PDPageContentStream contentStream = new PDPageContentStream(outputDocument, newPage)) {
                    contentStream.drawImage(
                            pageImage,
                            0,
                            0,
                            mediaBox.getWidth(),
                            mediaBox.getHeight()
                    );
                }
            }

            outputDocument.save(outputPdf);
        }
    }

    private static long parseSizeToBytes(String size) {
        String value = size.trim().toUpperCase(Locale.ROOT);

        if (value.endsWith("KB")) {
            return parseNumber(value.replace("KB", "")) * 1024L;
        }

        if (value.endsWith("MB")) {
            return parseNumber(value.replace("MB", "")) * 1024L * 1024L;
        }

        if (value.endsWith("GB")) {
            return parseNumber(value.replace("GB", "")) * 1024L * 1024L * 1024L;
        }

        return Long.parseLong(value);
    }

    private static long parseNumber(String value) {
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
        return String.format(Locale.ROOT, "%.2f MB", mb);
    }
}