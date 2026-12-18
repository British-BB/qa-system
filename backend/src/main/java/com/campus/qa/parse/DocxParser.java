package com.campus.qa.parse;

import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.xwpf.usermodel.XWPFStyles;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class DocxParser implements DocumentParser {

    private static final Pattern HEADING_STYLE = Pattern.compile("(?i)^\\s*(?:heading|标题)\\s*([1-3])\\s*$");

    @Override
    public ParsedDocument parse(Path file, String fileType) throws Exception {
        List<ParsedBlock> blocks = new ArrayList<>();
        String[] headingPath = new String[3];
        try (InputStream in = Files.newInputStream(file); XWPFDocument document = new XWPFDocument(in)) {
            // Body elements keep paragraphs and tables in their real document order.
            for (IBodyElement element : document.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    String text = paragraph.getText() == null ? "" : paragraph.getText().trim();
                    if (text.isEmpty()) {
                        continue;
                    }
                    int level = headingLevel(paragraph, document);
                    if (level > 0) {
                        headingPath[level - 1] = text;
                        for (int i = level; i < headingPath.length; i++) {
                            headingPath[i] = null;
                        }
                        continue;
                    }
                    blocks.add(new ParsedBlock(null, joinPath(headingPath), text));
                } else if (element instanceof XWPFTable table) {
                    StringBuilder tableText = new StringBuilder();
                    for (XWPFTableRow row : table.getRows()) {
                        List<String> cells = new ArrayList<>();
                        for (XWPFTableCell cell : row.getTableCells()) {
                            cells.add(cell.getText().replaceAll("\\s+", " ").trim());
                        }
                        tableText.append(String.join(" | ", cells)).append('\n');
                    }
                    String text = tableText.toString().trim();
                    if (!text.isEmpty()) {
                        blocks.add(new ParsedBlock(null, joinPath(headingPath), text));
                    }
                }
            }
        }
        ParsedDocument result = new ParsedDocument();
        result.setBlocks(blocks);
        result.setPageCount(0);
        return result;
    }

    private int headingLevel(XWPFParagraph paragraph, XWPFDocument document) {
        String styleId = paragraph.getStyleID();
        if (styleId == null) {
            return 0;
        }
        int level = parseHeading(styleId);
        if (level > 0) {
            return level;
        }
        XWPFStyles styles = document.getStyles();
        if (styles == null) {
            return 0;
        }
        XWPFStyle style = styles.getStyle(styleId);
        if (style == null) {
            return 0;
        }
        level = parseHeading(style.getName());
        if (level > 0) {
            return level;
        }
        String basedOn = style.getBasisStyleID();
        if (basedOn != null) {
            XWPFStyle base = styles.getStyle(basedOn);
            if (base != null) {
                return parseHeading(base.getName());
            }
        }
        return 0;
    }

    private int parseHeading(String styleName) {
        if (styleName == null) {
            return 0;
        }
        Matcher matcher = HEADING_STYLE.matcher(styleName);
        if (matcher.matches()) {
            return Integer.parseInt(matcher.group(1));
        }
        return 0;
    }

    private String joinPath(String[] path) {
        StringBuilder joined = new StringBuilder();
        for (String part : path) {
            if (part != null && !part.isBlank()) {
                if (joined.length() > 0) {
                    joined.append(" / ");
                }
                joined.append(part);
            }
        }
        return joined.length() == 0 ? null : joined.toString();
    }
}
