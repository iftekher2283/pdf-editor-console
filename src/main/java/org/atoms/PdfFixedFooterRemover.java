package org.atoms;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;

public class PdfFixedFooterRemover {

    // Change these values as needed
    private static final Path INPUT_PDF = Path.of("input.pdf");
    private static final Path OUTPUT_PDF = Path.of("footer_removed.pdf");

    /*
     * Footer height in PDF points.
     *
     * 72 points = 1 inch
     *
     * Examples:
     * 36 = 0.5 inch
     * 50 = 0.69 inch
     * 72 = 1 inch
     */
    private static final float FOOTER_HEIGHT_POINTS = 50f;

    public static void main(String[] args) throws Exception {
        Path inputPdf = INPUT_PDF;
        Path outputPdf = OUTPUT_PDF;
        float footerHeightPoints = FOOTER_HEIGHT_POINTS;

        // Optional command-line usage:
        // java PdfFixedFooterRemover input.pdf output.pdf 50
        if (args.length == 3) {
            inputPdf = Path.of(args[0]);
            outputPdf = Path.of(args[1]);
            footerHeightPoints = Float.parseFloat(args[2]);
        }

        removeFooter(inputPdf, outputPdf, footerHeightPoints);
    }

    private static void removeFooter(
            Path inputPdf,
            Path outputPdf,
            float footerHeightPoints
    ) throws Exception {

        if (!Files.exists(inputPdf)) {
            throw new IllegalArgumentException("Input PDF not found: " + inputPdf);
        }

        if (inputPdf.toAbsolutePath().equals(outputPdf.toAbsolutePath())) {
            throw new IllegalArgumentException("Input and output file must be different.");
        }

        if (footerHeightPoints <= 0) {
            throw new IllegalArgumentException("Footer height must be greater than zero.");
        }

        try (PDDocument document = Loader.loadPDF(inputPdf.toFile())) {
            int totalPages = document.getNumberOfPages();

            for (int pageIndex = 0; pageIndex < totalPages; pageIndex++) {
                PDPage page = document.getPage(pageIndex);
                hideFooterArea(document, page, footerHeightPoints);

                System.out.println("Footer removed from page: " + (pageIndex + 1));
            }

            document.save(outputPdf.toFile());

            System.out.println();
            System.out.println("Footer removal completed.");
            System.out.println("Input: " + inputPdf);
            System.out.println("Output: " + outputPdf);
            System.out.println("Footer height: " + footerHeightPoints + " points");
        }
    }

    private static void hideFooterArea(
            PDDocument document,
            PDPage page,
            float footerHeightPoints
    ) throws Exception {

        /*
         * cropBox represents the visible page area.
         * The bottom-left coordinate is not always 0,0,
         * so we use cropBox values instead of hardcoded coordinates.
         */
        PDRectangle cropBox = page.getCropBox();

        float x = cropBox.getLowerLeftX();
        float y = cropBox.getLowerLeftY();
        float width = cropBox.getWidth();
        float height = Math.min(footerHeightPoints, cropBox.getHeight());

        /*
         * AppendMode.APPEND adds drawing commands after existing content.
         * So the white rectangle covers the footer visually.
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
}
