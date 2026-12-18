package com.campus.qa.parse;

import com.campus.qa.common.BizException;
import com.campus.qa.config.QaProperties;
import com.campus.qa.entity.DocChunk;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic chunker. Target 600 chars, hard max 900, overlap 120. Cuts at sentence
 * boundaries inside the last 30% of the window; never cuts inside a Latin word or number;
 * merges chunks shorter than 40 chars into their neighbour; caps the document at 3000 chunks.
 */
@Component
@RequiredArgsConstructor
public class TextChunker {

    private static final String SENTENCE_ENDS = "。！？；";
    private static final String ASCII_SENTENCE_ENDS = ".!?;";
    private static final int MAX_HEADING_LENGTH = 255;

    private final QaProperties properties;

    public List<DocChunk> chunk(ParsedDocument parsed, Long documentId) {
        QaProperties.Chunking cfg = properties.getChunking();
        List<DocChunk> chunks = new ArrayList<>();
        if (parsed == null || parsed.getBlocks() == null || parsed.getBlocks().isEmpty()) {
            return chunks;
        }

        // Consecutive blocks that share a page and heading are one segment, so a chunk
        // never mixes text from two pages or two headings.
        StringBuilder segment = new StringBuilder();
        Integer segmentPage = null;
        String segmentHeading = null;
        boolean open = false;
        for (ParsedBlock block : parsed.getBlocks()) {
            if (block == null || block.getText() == null || block.getText().isBlank()) {
                continue;
            }
            boolean sameSegment = open && Objects.equals(segmentPage, block.getPageNo())
                    && Objects.equals(segmentHeading, block.getHeading());
            if (open && !sameSegment) {
                appendSegment(chunks, documentId, segmentPage, segmentHeading, segment.toString(), cfg);
                segment.setLength(0);
            }
            if (!sameSegment) {
                segmentPage = block.getPageNo();
                segmentHeading = block.getHeading();
            }
            if (segment.length() > 0) {
                segment.append('\n');
            }
            segment.append(block.getText());
            open = true;
        }
        if (open && segment.length() > 0) {
            appendSegment(chunks, documentId, segmentPage, segmentHeading, segment.toString(), cfg);
        }

        mergeShortChunks(chunks, cfg);
        if (chunks.size() > cfg.getMaxChunks()) {
            throw BizException.badRequest("The document produces " + chunks.size()
                    + " chunks, above the limit of " + cfg.getMaxChunks() + ". Please split it into smaller files.");
        }
        for (int i = 0; i < chunks.size(); i++) {
            DocChunk chunk = chunks.get(i);
            chunk.setChunkIndex(i);
            chunk.setCharCount(chunk.getContent().codePointCount(0, chunk.getContent().length()));
        }
        return chunks;
    }

    private void appendSegment(List<DocChunk> chunks, Long documentId, Integer pageNo, String heading,
                               String rawText, QaProperties.Chunking cfg) {
        String text = normalize(rawText);
        if (text.isEmpty()) {
            return;
        }
        String safeHeading = heading;
        if (safeHeading != null && safeHeading.length() > MAX_HEADING_LENGTH) {
            safeHeading = safeHeading.substring(0, MAX_HEADING_LENGTH);
        }
        for (String piece : splitSegment(text, cfg)) {
            DocChunk chunk = new DocChunk();
            chunk.setDocumentId(documentId);
            chunk.setPageNo(pageNo);
            chunk.setHeading(safeHeading);
            chunk.setContent(piece);
            chunk.setCharCount(piece.length());
            chunks.add(chunk);
        }
    }

    private List<String> splitSegment(String text, QaProperties.Chunking cfg) {
        List<String> pieces = new ArrayList<>();
        int len = text.length();
        int pos = 0;
        while (pos < len) {
            int remaining = len - pos;
            int end;
            if (remaining <= cfg.getTarget()) {
                end = len;
            } else {
                int targetEnd = Math.min(pos + cfg.getTarget(), len);
                int lower = pos + (int) Math.floor(cfg.getTarget() * 0.70);
                end = findBoundary(text, lower, targetEnd);
                if (end < 0) {
                    int maxEnd = Math.min(pos + cfg.getMax(), len);
                    int lowerMax = Math.min(pos + (int) Math.floor(cfg.getMax() * 0.70), maxEnd);
                    end = findBoundary(text, lowerMax, maxEnd);
                    if (end < 0) {
                        end = adjustHardCut(text, pos, maxEnd, cfg);
                    }
                }
            }
            if (end <= pos) {
                end = Math.min(pos + cfg.getTarget(), len);
            }
            String piece = text.substring(pos, end).trim();
            if (!piece.isEmpty()) {
                pieces.add(piece);
            }
            if (end >= len) {
                break;
            }
            int next = end - cfg.getOverlap();
            if (next <= pos) {
                next = end;
            }
            pos = alignStart(text, next, pos, end);
        }
        return pieces;
    }

    /** Searches backwards for the last sentence end or blank line in [lower, upper]. */
    private int findBoundary(String text, int lower, int upper) {
        int from = Math.min(upper, text.length()) - 1;
        int to = Math.max(0, lower);
        for (int i = from; i >= to; i--) {
            char c = text.charAt(i);
            if (SENTENCE_ENDS.indexOf(c) >= 0) {
                return i + 1;
            }
            if (ASCII_SENTENCE_ENDS.indexOf(c) >= 0) {
                // A dot between digits belongs to a decimal number, not to a sentence end.
                if (c == '.' && i > 0 && i + 1 < text.length()
                        && Character.isDigit(text.charAt(i - 1)) && Character.isDigit(text.charAt(i + 1))) {
                    continue;
                }
                return i + 1;
            }
            if (c == '\n' && i > 0 && text.charAt(i - 1) == '\n') {
                return i + 1;
            }
        }
        return -1;
    }

    private int adjustHardCut(String text, int pos, int maxEnd, QaProperties.Chunking cfg) {
        int end = Math.min(maxEnd, text.length());
        if (end >= text.length()) {
            return text.length();
        }
        int guard = 0;
        while (end > pos + 1 && isLatinWordChar(text.charAt(end - 1)) && isLatinWordChar(text.charAt(end))
                && guard < 50) {
            end--;
            guard++;
        }
        if (end <= pos + cfg.getOverlap()) {
            end = maxEnd;
        }
        if (end > pos && end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))
                && Character.isLowSurrogate(text.charAt(end))) {
            end--;
        }
        return end;
    }

    private int alignStart(String text, int next, int pos, int end) {
        int start = next;
        if (start > 0 && start < text.length() && Character.isLowSurrogate(text.charAt(start))
                && Character.isHighSurrogate(text.charAt(start - 1))) {
            start--;
        }
        int guard = 0;
        while (start > pos && start < text.length() && isLatinWordChar(text.charAt(start))
                && isLatinWordChar(text.charAt(start - 1)) && guard < 50) {
            start--;
            guard++;
        }
        if (start <= pos) {
            start = end;
        }
        return start;
    }

    private void mergeShortChunks(List<DocChunk> chunks, QaProperties.Chunking cfg) {
        int min = cfg.getMin();
        for (int i = chunks.size() - 1; i >= 0; i--) {
            DocChunk chunk = chunks.get(i);
            if (chunk.getContent().length() >= min) {
                continue;
            }
            if (i > 0) {
                DocChunk previous = chunks.get(i - 1);
                previous.setContent(previous.getContent() + "\n" + chunk.getContent());
                chunks.remove(i);
            } else if (chunks.size() > 1) {
                DocChunk next = chunks.get(1);
                next.setContent(chunk.getContent() + "\n" + next.getContent());
                chunks.remove(0);
                i = 1;
            } else {
                throw BizException.badRequest("The document contains too little text to index (minimum "
                        + min + " characters).");
            }
        }
    }

    private String normalize(String text) {
        String t = text.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace('\t', ' ')
                .replaceAll(" {2,}", " ")
                .replaceAll("\\n{3,}", "\n\n");
        return t.trim();
    }

    private boolean isLatinWordChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }
}
