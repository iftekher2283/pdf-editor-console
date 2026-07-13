package org.atoms;

import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.multipdf.PDFMergerUtility;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class PdfMerger {
    public static void main(String[] args) {

        String[] pdfFiles = {
                "/home/mahmud/Office/Personal/Docs/Sajon/Med_Reports/Biopsy.pdf",
                "/home/mahmud/Office/Personal/Docs/Sajon/Med_Reports/Running prescription.pdf",
                "/home/mahmud/Office/Personal/Docs/Sajon/Med_Reports/Discharge Summary.pdf",
                "/home/mahmud/Office/Personal/Docs/Sajon/Med_Reports/Reports_Merged_060726_pages_7-65.pdf",
        };

        String outputPdf = "/home/mahmud/Office/Personal/Docs/Sajon/Med_Reports/Reports_Merged_120726.pdf";

        try {
            mergePdfs(pdfFiles, outputPdf);
            System.out.println("PDF merged successfully: " + outputPdf);
        } catch (Exception e) {
            System.err.println("Failed to merge PDFs: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void mergePdfs(String[] pdfFiles, String outputPdf) throws IOException {

        if (pdfFiles == null || pdfFiles.length == 0) {
            throw new IllegalArgumentException("PDF file list is empty.");
        }

        PDFMergerUtility merger = new PDFMergerUtility();

        for (String pdfFile : pdfFiles) {
            Path path = Path.of(pdfFile);

            if (!Files.exists(path)) {
                throw new IOException("File not found: " + pdfFile);
            }

            if (!Files.isRegularFile(path)) {
                throw new IOException("Invalid file path: " + pdfFile);
            }

            merger.addSource(path.toFile());
        }

        Path outputPath = Path.of(outputPdf);

        if (outputPath.getParent() != null) {
            Files.createDirectories(outputPath.getParent());
        }

        merger.setDestinationFileName(outputPath.toString());

        // Merges in the exact order added above
        merger.mergeDocuments(IOUtils.createMemoryOnlyStreamCache());
    }
}
