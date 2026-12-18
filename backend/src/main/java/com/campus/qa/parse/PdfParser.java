package com.campus.qa.parse;

import com.campus.qa.common.BizException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Component
public class PdfParser implements DocumentParser {

    private static final int MIN_CHARS = 200;

    @Override
    public ParsedDocument parse(Path file, String fileType) throws Exception {
        try (PDDocument document = load(file)) {
            int pageCount = document.getNumberOfPages();
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);

            List<ParsedBlock> blocks = new ArrayList<>();
            int totalChars = 0;
            // Extract one page at a time so every block carries its real page number.
            for (int page = 1; page <= pageCount; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(document).trim();
                if (text.isEmpty()) {
                    continue;
                }
                blocks.add(new ParsedBlock(page, null, text));
                totalChars += text.length();
            }
            if (totalChars < MIN_CHARS) {
                throw BizException.badRequest("No extractable text (the PDF is probably scanned)");
            }
            ParsedDocument result = new ParsedDocument();
            result.setBlocks(blocks);
            result.setPageCount(pageCount);
            return result;
        }
    }

    private PDDocument load(Path file) throws IOException {
        try {
            return Loader.loadPDF(file.toFile());
        } catch (InvalidPasswordException e) {
            throw BizException.badRequest("The PDF is password protected and cannot be indexed.");
        } catch (IOException e) {
            throw BizException.badRequest("The PDF file is corrupted or cannot be read.");
        }
    }
}
