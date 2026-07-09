package org.atoms;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.Splitter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class PdfPageSplitterWithFooterRemoval {

    // Change these values as needed
    private static final Path INPUT_PDF = Path.of("/home/mahmud/Office/Personal/Docs/Sajon/Visa/Visa.pdf");
    private static final Path OUTPUT_DIRECTORY = Path.of("/home/mahmud/Office/Personal/Docs/Sajon/Visa/");
    /*
     * Footer height to remove/hide from bottom of each page.
     *
     * PDF measurement:
     * 72 points = 1 inch
     *
     * Example:
     * 36 = 0.5 inch
     * 50 = 0.69 inch
     * 72 = 1 inch
     */
    private static final float FOOTER_HEIGHT_POINTS = 50f;

    public static void main(String[] args) throws Exception {
        Path inputPdf = INPUT_PDF;
        Path outputDirectory = OUTPUT_DIRECTORY;
        float footerHeightPoints = FOOTER_HEIGHT_POINTS;

        // Optional command-line usage:
        // java PdfPageSplitterWithFooterRemoval input.pdf split-pages 50
        if (args.length == 3) {
            inputPdf = Path.of(args[0]);
            outputDirectory = Path.of(args[1]);
            footerHeightPoints = Float.parseFloat(args[2]);
        }

        splitPdfAndRemoveFooter(inputPdf, outputDirectory, footerHeightPoints);
    }

    private static void splitPdfAndRemoveFooter(
            Path inputPdf,
            Path outputDirectory,
            float footerHeightPoints
    ) throws Exception {

        if (!Files.exists(inputPdf)) {
            throw new IllegalArgumentException("Input PDF not found: " + inputPdf);
        }

        if (footerHeightPoints < 0) {
            throw new IllegalArgumentException("Footer height cannot be negative.");
        }

        if (!Files.exists(outputDirectory)) {
            Files.createDirectories(outputDirectory);
        }

        String baseFileName = removePdfExtension(inputPdf.getFileName().toString());

        try (PDDocument sourceDocument = Loader.loadPDF(inputPdf.toFile())) {
            Splitter splitter = new Splitter();
            splitter.setSplitAtPage(1);

            List<PDDocument> splitDocuments = splitter.split(sourceDocument);

            int pageNumber = 1;

            for (PDDocument singlePageDocument : splitDocuments) {
                PDPage page = singlePageDocument.getPage(0);

                hideFooterArea(singlePageDocument, page, footerHeightPoints);

                Path outputFile = outputDirectory.resolve(
                        baseFileName + "_page_" + pageNumber + ".pdf"
                );

                try {
                    singlePageDocument.save(outputFile.toFile());
                    System.out.println("Created: " + outputFile);
                } finally {
                    singlePageDocument.close();
                }

                pageNumber++;
            }

            System.out.println();
            System.out.println("Splitting completed with footer removal.");
            System.out.println("Total pages created: " + splitDocuments.size());
            System.out.println("Output directory: " + outputDirectory.toAbsolutePath());
        }
    }

    private static void hideFooterArea(
            PDDocument document,
            PDPage page,
            float footerHeightPoints
    ) throws Exception {

        if (footerHeightPoints <= 0) {
            return;
        }

        /*
         * cropBox represents the visible page area.
         * The bottom-left coordinate is not always 0,0, so we use cropBox values.
         */
        PDRectangle cropBox = page.getCropBox();

        float x = cropBox.getLowerLeftX();
        float y = cropBox.getLowerLeftY();
        float width = cropBox.getWidth();
        float height = Math.min(footerHeightPoints, cropBox.getHeight());

        /*
         * AppendMode.APPEND means we add new drawing commands after existing content.
         * The white rectangle visually covers the footer.
         */
        try (PDPageContentStream contentStream = new PDPageContentStream(
                document,
                page,
                PDPageContentStream.AppendMode.APPEND,
                true,
                true
        )) {
            contentStream.setNonStrokingColor(Color.WHITE);
            contentStream.addRect(x, y, width, height);
            contentStream.fill();
        }
    }

    private static String removePdfExtension(String fileName) {
        String lower = fileName.toLowerCase();

        if (lower.endsWith(".pdf")) {
            return fileName.substring(0, fileName.length() - 4);
        }

        return fileName;
    }
}