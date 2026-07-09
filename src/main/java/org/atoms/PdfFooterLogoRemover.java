package org.atoms;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import org.apache.pdfbox.util.Matrix;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class PdfFooterLogoRemover {

    private static final Path INPUT_PDF = Path.of("input.pdf");
    private static final Path OUTPUT_PDF = Path.of("footer_logo_removed.pdf");

    /*
     * This is not footer height.
     * It only defines where to search for the logo.
     *
     * 0.35 means: search for logo images whose center is within
     * the lower 35% of the page.
     */
    private static final float BOTTOM_SEARCH_RATIO = 0.35f;

    /*
     * Small padding around detected logo.
     */
    private static final float MASK_PADDING_POINTS = 2f;

    public static void main(String[] args) throws Exception {
        Path inputPdf = INPUT_PDF;
        Path outputPdf = OUTPUT_PDF;
        float bottomSearchRatio = BOTTOM_SEARCH_RATIO;

        // Optional command-line usage:
        // java PdfFooterLogoRemover input.pdf output.pdf 0.35
        if (args.length == 3) {
            inputPdf = Path.of(args[0]);
            outputPdf = Path.of(args[1]);
            bottomSearchRatio = Float.parseFloat(args[2]);
        }

        removeFooterLogo(inputPdf, outputPdf, bottomSearchRatio);
    }

    private static void removeFooterLogo(
            Path inputPdf,
            Path outputPdf,
            float bottomSearchRatio
    ) throws Exception {

        if (!Files.exists(inputPdf)) {
            throw new IllegalArgumentException("Input PDF not found: " + inputPdf);
        }

        if (inputPdf.toAbsolutePath().equals(outputPdf.toAbsolutePath())) {
            throw new IllegalArgumentException("Input and output file must be different.");
        }

        if (bottomSearchRatio <= 0 || bottomSearchRatio > 1) {
            throw new IllegalArgumentException("Bottom search ratio must be between 0 and 1.");
        }

        try (PDDocument document = Loader.loadPDF(inputPdf.toFile())) {
            Map<Integer, List<ImageOccurrence>> pageLogoMap =
                    detectFooterLogoOccurrences(document, bottomSearchRatio);

            int totalRemoved = 0;

            for (int pageIndex = 0; pageIndex < document.getNumberOfPages(); pageIndex++) {
                PDPage page = document.getPage(pageIndex);

                List<ImageOccurrence> logosOnPage =
                        pageLogoMap.getOrDefault(pageIndex, Collections.emptyList());

                for (ImageOccurrence logo : logosOnPage) {
                    hideDetectedLogo(document, page, logo, MASK_PADDING_POINTS);
                    totalRemoved++;
                }
            }

            document.save(outputPdf.toFile());

            System.out.println("Footer-logo removal completed.");
            System.out.println("Input: " + inputPdf);
            System.out.println("Output: " + outputPdf);
            System.out.println("Total logos covered: " + totalRemoved);
        }
    }

    private static Map<Integer, List<ImageOccurrence>> detectFooterLogoOccurrences(
            PDDocument document,
            float bottomSearchRatio
    ) throws Exception {

        List<ImageOccurrence> allLowerPageImages = new ArrayList<>();

        for (int pageIndex = 0; pageIndex < document.getNumberOfPages(); pageIndex++) {
            PDPage page = document.getPage(pageIndex);

            LogoImageDetector detector = new LogoImageDetector(
                    page,
                    pageIndex,
                    bottomSearchRatio
            );

            detector.processPage(page);
            allLowerPageImages.addAll(detector.getDetectedImages());
        }

        Map<String, Set<Integer>> signatureToPages = new HashMap<>();

        for (ImageOccurrence occurrence : allLowerPageImages) {
            signatureToPages
                    .computeIfAbsent(occurrence.signature, k -> new HashSet<>())
                    .add(occurrence.pageIndex);
        }

        int totalPages = document.getNumberOfPages();

        /*
         * For multi-page PDFs, the footer logo should usually repeat.
         * For one-page PDFs, any detected lower-page image is treated as footer logo.
         */
        int minimumRepeatPageCount;

        if (totalPages == 1) {
            minimumRepeatPageCount = 1;
        } else {
            minimumRepeatPageCount = Math.max(2, (int) Math.ceil(totalPages * 0.50));
        }

        Set<String> footerLogoSignatures = new HashSet<>();

        for (Map.Entry<String, Set<Integer>> entry : signatureToPages.entrySet()) {
            if (entry.getValue().size() >= minimumRepeatPageCount) {
                footerLogoSignatures.add(entry.getKey());
            }
        }

        Map<Integer, List<ImageOccurrence>> pageLogoMap = new HashMap<>();

        for (ImageOccurrence occurrence : allLowerPageImages) {
            if (footerLogoSignatures.contains(occurrence.signature)) {
                pageLogoMap
                        .computeIfAbsent(occurrence.pageIndex, k -> new ArrayList<>())
                        .add(occurrence);
            }
        }

        if (pageLogoMap.isEmpty()) {
            System.out.println("No repeated footer logo image was detected.");
            System.out.println("Try increasing bottomSearchRatio, for example: 0.45");
        }

        return pageLogoMap;
    }

    private static void hideDetectedLogo(
            PDDocument document,
            PDPage page,
            ImageOccurrence logo,
            float padding
    ) throws Exception {

        PDRectangle cropBox = page.getCropBox();

        float x = Math.max(cropBox.getLowerLeftX(), logo.x - padding);
        float y = Math.max(cropBox.getLowerLeftY(), logo.y - padding);

        float right = Math.min(cropBox.getUpperRightX(), logo.x + logo.width + padding);
        float top = Math.min(cropBox.getUpperRightY(), logo.y + logo.height + padding);

        float width = Math.max(0, right - x);
        float height = Math.max(0, top - y);

        if (width <= 0 || height <= 0) {
            return;
        }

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

    private static class ImageOccurrence {

        private final int pageIndex;
        private final String signature;
        private final float x;
        private final float y;
        private final float width;
        private final float height;

        private ImageOccurrence(
                int pageIndex,
                String signature,
                float x,
                float y,
                float width,
                float height
        ) {
            this.pageIndex = pageIndex;
            this.signature = signature;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    private static class LogoImageDetector extends PDFGraphicsStreamEngine {

        private final PDPage page;
        private final int pageIndex;
        private final float bottomSearchRatio;
        private final List<ImageOccurrence> detectedImages = new ArrayList<>();

        private Point2D currentPoint;

        protected LogoImageDetector(
                PDPage page,
                int pageIndex,
                float bottomSearchRatio
        ) {
            super(page);
            this.page = page;
            this.pageIndex = pageIndex;
            this.bottomSearchRatio = bottomSearchRatio;
        }

        private List<ImageOccurrence> getDetectedImages() {
            return detectedImages;
        }

        @Override
        public void drawImage(PDImage pdImage) {
            try {
                Matrix ctm = getGraphicsState().getCurrentTransformationMatrix();

                Point2D p0 = ctm.transformPoint(0, 0);
                Point2D p1 = ctm.transformPoint(1, 0);
                Point2D p2 = ctm.transformPoint(0, 1);
                Point2D p3 = ctm.transformPoint(1, 1);

                float minX = (float) Math.min(
                        Math.min(p0.getX(), p1.getX()),
                        Math.min(p2.getX(), p3.getX())
                );

                float minY = (float) Math.min(
                        Math.min(p0.getY(), p1.getY()),
                        Math.min(p2.getY(), p3.getY())
                );

                float maxX = (float) Math.max(
                        Math.max(p0.getX(), p1.getX()),
                        Math.max(p2.getX(), p3.getX())
                );

                float maxY = (float) Math.max(
                        Math.max(p0.getY(), p1.getY()),
                        Math.max(p2.getY(), p3.getY())
                );

                float width = maxX - minX;
                float height = maxY - minY;

                if (width <= 0 || height <= 0) {
                    return;
                }

                PDRectangle cropBox = page.getCropBox();

                float pageBottom = cropBox.getLowerLeftY();
                float pageHeight = cropBox.getHeight();
                float bottomAreaTopY = pageBottom + pageHeight * bottomSearchRatio;

                float imageCenterY = minY + height / 2f;

                /*
                 * This only filters candidate images.
                 * The actual removed area is based on the detected logo size.
                 */
                if (imageCenterY > bottomAreaTopY) {
                    return;
                }

                String signature = createImageSignature(pdImage);

                detectedImages.add(new ImageOccurrence(
                        pageIndex,
                        signature,
                        minX,
                        minY,
                        width,
                        height
                ));

            } catch (Exception e) {
                System.out.println(
                        "Could not analyze image on page " +
                                (pageIndex + 1) +
                                ": " +
                                e.getMessage()
                );
            }
        }

        private String createImageSignature(PDImage pdImage) throws Exception {
            BufferedImage image = pdImage.getImage();

            if (image == null) {
                return "image-null-" + pdImage.getWidth() + "x" + pdImage.getHeight();
            }

            int thumbSize = 16;

            BufferedImage thumb = new BufferedImage(
                    thumbSize,
                    thumbSize,
                    BufferedImage.TYPE_INT_RGB
            );

            Graphics2D g = thumb.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, thumbSize, thumbSize);
            g.drawImage(image, 0, 0, thumbSize, thumbSize, null);
            g.dispose();

            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            digest.update(ByteBuffer.allocate(4).putInt(pdImage.getWidth()).array());
            digest.update(ByteBuffer.allocate(4).putInt(pdImage.getHeight()).array());

            for (int y = 0; y < thumbSize; y++) {
                for (int x = 0; x < thumbSize; x++) {
                    int rgb = thumb.getRGB(x, y);

                    digest.update((byte) ((rgb >> 16) & 0xFF));
                    digest.update((byte) ((rgb >> 8) & 0xFF));
                    digest.update((byte) (rgb & 0xFF));
                }
            }

            byte[] hash = digest.digest();

            StringBuilder sb = new StringBuilder();

            for (byte b : hash) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }

            return sb.toString();
        }

        @Override
        public void appendRectangle(
                Point2D p0,
                Point2D p1,
                Point2D p2,
                Point2D p3
        ) {
        }

        @Override
        public void clip(int windingRule) {
        }

        @Override
        public void moveTo(float x, float y) {
            currentPoint = new Point2D.Float(x, y);
        }

        @Override
        public void lineTo(float x, float y) {
            currentPoint = new Point2D.Float(x, y);
        }

        @Override
        public void curveTo(
                float x1,
                float y1,
                float x2,
                float y2,
                float x3,
                float y3
        ) {
            currentPoint = new Point2D.Float(x3, y3);
        }

        @Override
        public Point2D getCurrentPoint() {
            return currentPoint;
        }

        @Override
        public void closePath() {
        }

        @Override
        public void endPath() {
        }

        @Override
        public void strokePath() {
        }

        @Override
        public void fillPath(int windingRule) {
        }

        @Override
        public void fillAndStrokePath(int windingRule) {
        }

        @Override
        public void shadingFill(COSName shadingName) {
        }
    }
}