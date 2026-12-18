package com.campus.qa.parse;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TextParser implements DocumentParser {

    private static final Pattern MARKDOWN_HEADING = Pattern.compile("^(#{1,6})\\s+(.*)$");

    @Override
    public ParsedDocument parse(Path file, String fileType) throws IOException {
        String text = decode(Files.readAllBytes(file));
        List<ParsedBlock> blocks = new ArrayList<>();
        if ("md".equalsIgnoreCase(fileType)) {
            parseMarkdown(text, blocks);
        } else {
            parsePlain(text, blocks);
        }
        ParsedDocument result = new ParsedDocument();
        result.setBlocks(blocks);
        result.setPageCount(0);
        return result;
    }

    /** UTF-8 first (strict), GBK second: Chinese notes saved on Windows are frequently GBK. */
    private String decode(byte[] bytes) {
        String text;
        try {
            var decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            text = decoder.decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            text = new String(bytes, Charset.forName("GBK"));
        }
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        return text;
    }

    private void parsePlain(String text, List<ParsedBlock> blocks) {
        String clean = text.replace("\r\n", "\n").replace('\r', '\n').trim();
        if (!clean.isEmpty()) {
            blocks.add(new ParsedBlock(null, null, clean));
        }
    }

    private void parseMarkdown(String text, List<ParsedBlock> blocks) {
        String[] headingPath = new String[6];
        StringBuilder section = new StringBuilder();
        String currentHeading = null;
        for (String line : text.split("\n", -1)) {
            Matcher matcher = MARKDOWN_HEADING.matcher(line.trim());
            if (matcher.matches()) {
                flush(blocks, section, currentHeading);
                int level = matcher.group(1).length();
                String title = cleanInline(matcher.group(2));
                headingPath[level - 1] = title;
                for (int i = level; i < headingPath.length; i++) {
                    headingPath[i] = null;
                }
                currentHeading = joinPath(headingPath);
            } else {
                section.append(cleanInline(line)).append('\n');
            }
        }
        flush(blocks, section, currentHeading);
    }

    private String cleanInline(String line) {
        // Markdown markers are noise for retrieval; the heading text itself is kept.
        return line.replace("*", "").replace("`", "").replace("#", "");
    }

    private void flush(List<ParsedBlock> blocks, StringBuilder section, String heading) {
        String text = section.toString().trim();
        if (!text.isEmpty()) {
            blocks.add(new ParsedBlock(null, heading, text));
        }
        section.setLength(0);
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
