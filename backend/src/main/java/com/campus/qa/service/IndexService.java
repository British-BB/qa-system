package com.campus.qa.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.campus.qa.common.AuditAction;
import com.campus.qa.common.AuditModule;
import com.campus.qa.common.BizException;
import com.campus.qa.common.DocStatus;
import com.campus.qa.entity.CourseDocument;
import com.campus.qa.entity.DocChunk;
import com.campus.qa.mapper.CourseDocumentMapper;
import com.campus.qa.mapper.DocChunkMapper;
import com.campus.qa.mapper.QaCitationMapper;
import com.campus.qa.parse.DocumentParser;
import com.campus.qa.parse.ParsedDocument;
import com.campus.qa.parse.ParserFactory;
import com.campus.qa.parse.TextChunker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs on an indexer thread (never on the HTTP request thread). Parsing happens outside any
 * database transaction; only the short write phase is transactional. Concurrent indexers can
 * deadlock on the full-text index, so the write phase is retried a few times before giving up.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IndexService {

    private static final int WRITE_ATTEMPTS = 4;

    private final CourseDocumentMapper documentMapper;
    private final DocChunkMapper chunkMapper;
    private final QaCitationMapper citationMapper;
    private final ParserFactory parserFactory;
    private final TextChunker textChunker;
    private final AuditService auditService;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    public void indexDocument(Long documentId) {
        CourseDocument document = documentMapper.selectById(documentId);
        if (document == null) {
            // The document was deleted before the job started.
            return;
        }
        String previousStatus = document.getStatus();
        Long uploaderId = document.getUploaderId();
        try {
            Path file = resolveStoredPath(document.getStoredPath());
            if (!Files.exists(file)) {
                throw BizException.badRequest("The stored file is missing on the server.");
            }
            DocumentParser parser = parserFactory.getParser(document.getFileType());
            ParsedDocument parsed = parser.parse(file, document.getFileType());
            if (parsed.getBlocks() == null || parsed.getBlocks().isEmpty()) {
                throw BizException.badRequest("No extractable text was found in the document.");
            }
            List<DocChunk> chunks = textChunker.chunk(parsed, documentId);
            if (chunks.isEmpty()) {
                throw BizException.badRequest("No extractable text was found in the document.");
            }
            writeIndexed(documentId, chunks, parsed.getPageCount(), previousStatus, uploaderId);
        } catch (Exception e) {
            log.error("Indexing failed for document {}", documentId, e);
            markFailed(documentId, previousStatus, uploaderId, readableReason(e));
        }
    }

    private void writeIndexed(Long documentId, List<DocChunk> chunks, int pageCount,
                              String previousStatus, Long uploaderId) {
        for (int attempt = 1; attempt <= WRITE_ATTEMPTS; attempt++) {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    if (documentMapper.selectById(documentId) == null) {
                        // Deleted while parsing: never store orphan chunks.
                        return;
                    }
                    // Re-indexing must not leave old chunks (or citations pointing at them) behind.
                    citationMapper.deleteByChunkDocumentId(documentId);
                    chunkMapper.deleteByDocumentId(documentId);
                    chunkMapper.insertBatch(chunks);
                    documentMapper.update(null, new LambdaUpdateWrapper<CourseDocument>()
                            .eq(CourseDocument::getId, documentId)
                            .set(CourseDocument::getStatus, DocStatus.INDEXED.name())
                            .set(CourseDocument::getPageCount, pageCount)
                            .set(CourseDocument::getChunkCount, chunks.size())
                            .set(CourseDocument::getParseError, null));

                    Map<String, Object> before = new LinkedHashMap<>();
                    before.put("status", previousStatus);
                    Map<String, Object> after = new LinkedHashMap<>();
                    after.put("status", DocStatus.INDEXED.name());
                    after.put("chunkCount", chunks.size());
                    after.put("pageCount", pageCount);
                    auditService.log(uploaderId, AuditModule.DOCUMENT, AuditAction.INDEXED,
                            documentId, before, after);
                });
                return;
            } catch (ConcurrencyFailureException e) {
                log.warn("Concurrency conflict while writing document {} (attempt {}/{})",
                        documentId, attempt, WRITE_ATTEMPTS);
                if (attempt == WRITE_ATTEMPTS) {
                    throw e;
                }
                sleepQuietly(50L * attempt);
            }
        }
    }

    private void markFailed(Long documentId, String previousStatus, Long uploaderId, String reason) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                if (documentMapper.selectById(documentId) == null) {
                    return;
                }
                citationMapper.deleteByChunkDocumentId(documentId);
                chunkMapper.deleteByDocumentId(documentId);
                documentMapper.update(null, new LambdaUpdateWrapper<CourseDocument>()
                        .eq(CourseDocument::getId, documentId)
                        .set(CourseDocument::getStatus, DocStatus.FAILED.name())
                        .set(CourseDocument::getParseError, reason)
                        .set(CourseDocument::getChunkCount, 0));
                Map<String, Object> before = new LinkedHashMap<>();
                before.put("status", previousStatus);
                Map<String, Object> after = new LinkedHashMap<>();
                after.put("status", DocStatus.FAILED.name());
                after.put("parseError", reason);
                auditService.log(uploaderId, AuditModule.DOCUMENT, AuditAction.INDEX_FAILED,
                        documentId, before, after);
            });
        } catch (Exception e) {
            log.warn("Could not persist the FAILED state for document {}", documentId, e);
        }
    }

    /** Short and readable for the DB; the full stack trace goes to the server log. */
    private String readableReason(Exception e) {
        if (e instanceof ConcurrencyFailureException) {
            return "Indexing failed because the database was busy. Please retry.";
        }
        String message = e.getMessage();
        if (message == null || message.isBlank()) {
            message = e.getClass().getSimpleName();
        }
        message = message.replaceAll("\\s+", " ").trim();
        if (!(e instanceof BizException)) {
            message = "Could not parse the document: " + message;
        }
        return message.length() > 300 ? message.substring(0, 300) : message;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private Path resolveStoredPath(String storedPath) {
        Path root = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path file = root.resolve(storedPath).normalize();
        if (!file.startsWith(root)) {
            throw BizException.badRequest("Invalid stored file path.");
        }
        return file;
    }
}
