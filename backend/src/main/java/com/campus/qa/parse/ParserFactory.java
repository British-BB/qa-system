package com.campus.qa.parse;

import com.campus.qa.common.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ParserFactory {

    private final PdfParser pdfParser;
    private final DocxParser docxParser;
    private final TextParser textParser;

    public DocumentParser getParser(String fileType) {
        if (fileType == null) {
            throw BizException.badRequest("Unsupported file type.");
        }
        return switch (fileType.toLowerCase()) {
            case "pdf" -> pdfParser;
            case "docx" -> docxParser;
            case "txt", "md" -> textParser;
            default -> throw BizException.badRequest("Unsupported file type: " + fileType);
        };
    }
}
