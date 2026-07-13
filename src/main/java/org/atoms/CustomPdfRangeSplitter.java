package org.atoms;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CustomPdfRangeSplitter {

    // Change these values as needed
    private static final Path INPUT_PDF = Path.of("/home/mahmud/Office/Personal/Docs/Sajon/Med_Reports/Reports_Merged_060726.pdf");
    private static final Path OUTPUT_DIRECTORY = Path.of("/home/mahmud/Office/Personal/Docs/Sajon/Med_Reports/");

    /*
     * Supported formats:
     *
     * "1-3"          -> pages 1 to 3
     * "5"            -> page 5 only
     * "1-3,5,8-10"  -> multiple output PDFs
     */
    private static final String PAGE_RANGES = "7-65";

    public static void main(String[] args) throws Exception {
        Path inputPdf = INPUT_PDF;
        Path outputDirectory = OUTPUT_DIRECTORY;
        String pageRanges = PAGE_RANGES;

        // Optional command-line usage:
        // java CustomPdfRangeSplitter input.pdf output-folder "1-3,5,8-10"
        if (args.length == 3) {
            inputPdf = Path.of(args[0]);
            outputDirectory = Path.of(args[1]);
            pageRanges = args[2];
        }

        splitByPageRanges(inputPdf, outputDirectory, pageRanges);
    }

    private static void splitByPageRanges(
            Path inputPdf,
            Path outputDirectory,
            String pageRanges
    ) throws Exception {

        if (!Files.exists(inputPdf)) {
            throw new IllegalArgumentException("Input PDF not found: " + inputPdf);
        }

        if (pageRanges == null || pageRanges.trim().isEmpty()) {
            throw new IllegalArgumentException("Page ranges cannot be empty.");
        }

        Files.createDirectories(outputDirectory);

        String baseFileName = removePdfExtension(inputPdf.getFileName().toString());

        try (PDDocument sourceDocument = Loader.loadPDF(inputPdf.toFile())) {
            int totalPages = sourceDocument.getNumberOfPages();

            List<PageRange> ranges = parsePageRanges(pageRanges, totalPages);

            for (PageRange range : ranges) {
                Path outputFile = outputDirectory.resolve(
                        baseFileName + "_pages_" + range.fileNamePart() + ".pdf"
                );

                createPdfForRange(sourceDocument, outputFile, range);

                System.out.println(
                        "Created: " + outputFile +
                                " | Pages: " + range.displayName()
                );
            }

            System.out.println();
            System.out.println("Custom PDF splitting completed.");
            System.out.println("Input PDF: " + inputPdf);
            System.out.println("Total pages: " + totalPages);
            System.out.println("Output directory: " + outputDirectory.toAbsolutePath());
        }
    }

    private static void createPdfForRange(
            PDDocument sourceDocument,
            Path outputFile,
            PageRange range
    ) throws Exception {

        try (PDDocument outputDocument = new PDDocument()) {
            /*
             * Page numbers provided by user are 1-based.
             * PDFBox page indexes are 0-based.
             */
            for (int pageNumber = range.startPage; pageNumber <= range.endPage; pageNumber++) {
                outputDocument.importPage(sourceDocument.getPage(pageNumber - 1));
            }

            outputDocument.save(outputFile.toFile());
        }
    }

    private static List<PageRange> parsePageRanges(
            String pageRanges,
            int totalPages
    ) {
        List<PageRange> ranges = new ArrayList<>();

        String[] parts = pageRanges.split(",");

        for (String part : parts) {
            String value = part.trim();

            if (value.isEmpty()) {
                continue;
            }

            PageRange range;

            if (value.contains("-")) {
                String[] startEnd = value.split("-");

                if (startEnd.length != 2) {
                    throw new IllegalArgumentException("Invalid page range: " + value);
                }

                int startPage = parsePositiveInt(startEnd[0].trim(), value);
                int endPage = parsePositiveInt(startEnd[1].trim(), value);

                range = new PageRange(startPage, endPage);

            } else {
                int page = parsePositiveInt(value, value);
                range = new PageRange(page, page);
            }

            validateRange(range, totalPages);
            ranges.add(range);
        }

        if (ranges.isEmpty()) {
            throw new IllegalArgumentException("No valid page ranges found.");
        }

        return ranges;
    }

    private static int parsePositiveInt(String text, String originalRange) {
        try {
            int number = Integer.parseInt(text);

            if (number <= 0) {
                throw new IllegalArgumentException();
            }

            return number;

        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid page number in range: " + originalRange);
        }
    }

    private static void validateRange(
            PageRange range,
            int totalPages
    ) {
        if (range.startPage > range.endPage) {
            throw new IllegalArgumentException(
                    "Invalid range: " + range.displayName() +
                            ". Start page cannot be greater than end page."
            );
        }

        if (range.startPage < 1 || range.endPage > totalPages) {
            throw new IllegalArgumentException(
                    "Invalid range: " + range.displayName() +
                            ". PDF has only " + totalPages + " pages."
            );
        }
    }

    private static String removePdfExtension(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);

        if (lower.endsWith(".pdf")) {
            return fileName.substring(0, fileName.length() - 4);
        }

        return fileName;
    }

    private static class PageRange {
        private final int startPage;
        private final int endPage;

        private PageRange(int startPage, int endPage) {
            this.startPage = startPage;
            this.endPage = endPage;
        }

        private String displayName() {
            if (startPage == endPage) {
                return String.valueOf(startPage);
            }

            return startPage + "-" + endPage;
        }

        private String fileNamePart() {
            return displayName();
        }
    }
}
