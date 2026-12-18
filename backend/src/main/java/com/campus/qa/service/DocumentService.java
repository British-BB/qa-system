package com.campus.qa.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.qa.common.AuditAction;
import com.campus.qa.common.AuditModule;
import com.campus.qa.common.BizException;
import com.campus.qa.common.CourseStatus;
import com.campus.qa.common.DocStatus;
import com.campus.qa.common.LoginUser;
import com.campus.qa.common.PageResult;
import com.campus.qa.common.UserContext;
import com.campus.qa.common.Visibility;
import com.campus.qa.config.AsyncConfig;
import com.campus.qa.entity.Course;
import com.campus.qa.entity.CourseDocument;
import com.campus.qa.entity.DocChunk;
import com.campus.qa.mapper.CourseDocumentMapper;
import com.campus.qa.mapper.CourseMapper;
import com.campus.qa.mapper.DocChunkMapper;
import com.campus.qa.mapper.QaCitationMapper;
import com.campus.qa.vo.ChunkDetailVO;
import com.campus.qa.vo.ChunkVO;
import com.campus.qa.vo.DocumentVO;
import com.campus.qa.vo.UploadResponseVO;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of("pdf", "docx", "txt", "md");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}]");

    private final CourseDocumentMapper documentMapper;
    private final CourseMapper courseMapper;
    private final DocChunkMapper chunkMapper;
    private final QaCitationMapper citationMapper;
    private final IndexService indexService;
    private final AuditService auditService;

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    @Resource(name = AsyncConfig.INDEX_EXECUTOR)
    private ThreadPoolTaskExecutor indexExecutor;

    // ------------------------------------------------------------------ upload / import

    @Transactional
    public UploadResponseVO upload(MultipartFile file, Long courseId, String title, String visibility,
                                   LoginUser actor) {
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("The uploaded file is empty.");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw BizException.payloadTooLarge("File is too large. The maximum size is 20 MB.");
        }
        String originalName = sanitizeFileName(file.getOriginalFilename());
        String ext = extensionOf(originalName);
        if (!ALLOWED_TYPES.contains(ext)) {
            throw BizException.badRequest("Only PDF, DOCX, TXT and Markdown files are supported");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BizException(500, "Could not read the uploaded file.");
        }
        if (bytes.length == 0) {
            throw BizException.badRequest("The uploaded file is empty.");
        }
        if (bytes.length > MAX_FILE_BYTES) {
            throw BizException.payloadTooLarge("File is too large. The maximum size is 20 MB.");
        }
        if (!matchesMagic(ext, bytes)) {
            throw BizException.badRequest("The file content does not match its extension. "
                    + "Only valid PDF, DOCX, TXT and Markdown files are supported");
        }

        Course course = requireCourse(courseId);
        if (!CourseStatus.ACTIVE.name().equals(course.getStatus())) {
            throw BizException.badRequest("This course is not active.");
        }
        if (actor.isInstructor() && !course.getOwnerId().equals(actor.id())) {
            throw BizException.forbidden("You can only upload materials to courses you own.");
        }
        String targetVisibility = parseVisibility(visibility);
        String displayTitle = resolveTitle(title, originalName);
        return storeDocument(bytes, originalName, ext, displayTitle, course, actor.id(), targetVisibility, actor);
    }

    /**
     * Used by the demo profile endpoint: the sample is attributed to the course owner so the
     * instructor dashboard shows it, while the audit row records the admin who triggered it.
     */
    @Transactional
    public UploadResponseVO importSample(Path sampleFile, Long courseId, LoginUser actor) {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(sampleFile);
        } catch (IOException e) {
            throw new BizException(500, "Could not read the sample file " + sampleFile.getFileName() + ".");
        }
        String originalName = sanitizeFileName(sampleFile.getFileName().toString());
        String ext = extensionOf(originalName);
        if (!ALLOWED_TYPES.contains(ext)) {
            throw BizException.badRequest("Sample file " + originalName + " has an unsupported type.");
        }
        if (bytes.length == 0 || !matchesMagic(ext, bytes)) {
            throw BizException.badRequest("Sample file " + originalName + " is empty or invalid.");
        }
        Course course = requireCourse(courseId);
        if (!CourseStatus.ACTIVE.name().equals(course.getStatus())) {
            throw BizException.badRequest("This course is not active.");
        }
        return storeDocument(bytes, originalName, ext, resolveTitle(null, originalName), course,
                course.getOwnerId(), Visibility.PUBLIC.name(), actor);
    }

    private UploadResponseVO storeDocument(byte[] bytes, String originalName, String ext, String title,
                                           Course course, Long uploaderId, String visibility, LoginUser actor) {
        String checksum = sha256(bytes);
        CourseDocument existing = findDuplicate(course.getId(), checksum);
        if (existing != null) {
            return duplicateResponse(existing);
        }

        String month = YearMonth.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        String storedPath = month + "/" + UUID.randomUUID() + "." + ext;
        Path root = uploadRoot();
        Path target = root.resolve(storedPath).normalize();
        if (!target.startsWith(root)) {
            throw new BizException(500, "Could not resolve the upload path.");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException e) {
            log.error("Could not store uploaded file", e);
            throw new BizException(500, "Could not store the uploaded file on the server.");
        }

        CourseDocument document = new CourseDocument();
        document.setCourseId(course.getId());
        document.setUploaderId(uploaderId);
        document.setTitle(title);
        document.setOriginalName(originalName);
        document.setStoredPath(storedPath);
        document.setFileType(ext);
        document.setSizeBytes((long) bytes.length);
        document.setPageCount(0);
        document.setStatus(DocStatus.PARSING.name());
        document.setChunkCount(0);
        document.setChecksum(checksum);
        document.setVisibility(visibility);
        try {
            documentMapper.insert(document);
            auditService.log(actor.id(), AuditModule.DOCUMENT, AuditAction.UPLOAD,
                    document.getId(), null, snapshot(document));
        } catch (DuplicateKeyException e) {
            deleteQuietly(target);
            CourseDocument raced = findDuplicate(course.getId(), checksum);
            if (raced != null) {
                return duplicateResponse(raced);
            }
            throw e;
        } catch (RuntimeException e) {
            deleteQuietly(target);
            throw e;
        }

        scheduleIndex(document.getId());

        UploadResponseVO response = new UploadResponseVO();
        response.setDocumentId(document.getId());
        response.setDuplicated(false);
        response.setStatus(document.getStatus());
        response.setTitle(document.getTitle());
        response.setMessage("Upload accepted. Indexing has started.");
        return response;
    }

    private UploadResponseVO duplicateResponse(CourseDocument existing) {
        UploadResponseVO response = new UploadResponseVO();
        response.setDocumentId(existing.getId());
        response.setDuplicated(true);
        response.setStatus(existing.getStatus());
        response.setTitle(existing.getTitle());
        response.setMessage("This file already exists in the course.");
        return response;
    }

    private CourseDocument findDuplicate(Long courseId, String checksum) {
        return documentMapper.selectOne(new LambdaQueryWrapper<CourseDocument>()
                .eq(CourseDocument::getCourseId, courseId)
                .eq(CourseDocument::getChecksum, checksum));
    }

    // ------------------------------------------------------------------ re-index / delete

    @Transactional
    public DocumentVO reindex(Long id, LoginUser actor) {
        CourseDocument document = requireDocument(id);
        assertCanManage(document);
        if (DocStatus.isParsing(document.getStatus())) {
            throw BizException.badRequest("This document is already being indexed. Please wait until it finishes.");
        }
        Map<String, Object> before = snapshot(document);
        citationMapper.deleteByChunkDocumentId(id);
        chunkMapper.deleteByDocumentId(id);
        documentMapper.update(null, new LambdaUpdateWrapper<CourseDocument>()
                .eq(CourseDocument::getId, id)
                .set(CourseDocument::getStatus, DocStatus.PARSING.name())
                .set(CourseDocument::getParseError, null)
                .set(CourseDocument::getChunkCount, 0));
        Map<String, Object> after = snapshot(document);
        after.put("status", DocStatus.PARSING.name());
        after.put("parseError", null);
        after.put("chunkCount", 0);
        auditService.log(actor.id(), AuditModule.DOCUMENT, AuditAction.REINDEX, id, before, after);
        scheduleIndex(id);
        return documentMapper.selectVoById(id);
    }

    @Transactional
    public void delete(Long id, LoginUser actor) {
        CourseDocument document = requireDocument(id);
        assertCanManage(document);
        Map<String, Object> before = snapshot(document);
        citationMapper.deleteByChunkDocumentId(id);
        chunkMapper.deleteByDocumentId(id);
        documentMapper.deleteById(id);
        auditService.log(actor.id(), AuditModule.DOCUMENT, AuditAction.DELETE, id, before, null);
        deleteFileAfterCommit(resolveStoredPath(document.getStoredPath()));
    }

    // ------------------------------------------------------------------ queries

    public PageResult<DocumentVO> page(String keyword, String status, Long courseId, Long uploaderId,
                                       int page, int size, LoginUser actor) {
        if (status != null && !status.isBlank() && !DocStatus.isValid(status)) {
            throw BizException.badRequest("Status must be UPLOADED, PARSING, INDEXED or FAILED.");
        }
        // An instructor only ever sees their own uploads; the admin may filter by uploader.
        Long effectiveUploader = actor.isInstructor() ? actor.id() : uploaderId;
        IPage<DocumentVO> result = documentMapper.selectVoPage(
                new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)),
                keyword, status == null || status.isBlank() ? null : status, courseId, effectiveUploader);
        return PageResult.of(result);
    }

    public DocumentVO get(Long id) {
        CourseDocument document = requireDocument(id);
        assertCanRead(document);
        return documentMapper.selectVoById(id);
    }

    @Transactional
    public DocumentVO updateVisibility(Long id, String visibility, LoginUser actor) {
        CourseDocument document = requireDocument(id);
        assertCanManage(document);
        String target = parseVisibility(visibility);
        if (target.equals(document.getVisibility())) {
            return documentMapper.selectVoById(id);
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("id", id);
        before.put("visibility", document.getVisibility());
        documentMapper.update(null, new LambdaUpdateWrapper<CourseDocument>()
                .eq(CourseDocument::getId, id)
                .set(CourseDocument::getVisibility, target));
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", id);
        after.put("visibility", target);
        auditService.log(actor.id(), AuditModule.DOCUMENT, AuditAction.VISIBILITY, id, before, after);
        return documentMapper.selectVoById(id);
    }

    public PageResult<ChunkVO> chunks(Long id, int page, int size, LoginUser actor) {
        CourseDocument document = requireDocument(id);
        assertCanManage(document);
        Page<DocChunk> result = chunkMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)),
                new LambdaQueryWrapper<DocChunk>()
                        .eq(DocChunk::getDocumentId, id)
                        .orderByAsc(DocChunk::getChunkIndex));
        List<ChunkVO> list = result.getRecords().stream().map(this::toChunkVo).toList();
        return PageResult.of(list, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public ChunkDetailVO getChunkForCitation(Long chunkId) {
        DocChunk chunk = chunkMapper.selectById(chunkId);
        if (chunk == null) {
            throw BizException.notFound("Passage not found.");
        }
        CourseDocument document = requireDocument(chunk.getDocumentId());
        assertCanRead(document);
        ChunkDetailVO detail = chunkMapper.selectChunkDetail(chunkId);
        if (detail == null) {
            throw BizException.notFound("Passage not found.");
        }
        return detail;
    }

    public FileResource getFile(Long id) {
        CourseDocument document = requireDocument(id);
        assertCanRead(document);
        Path file = resolveStoredPath(document.getStoredPath());
        if (!Files.exists(file)) {
            throw BizException.notFound("The stored file is missing on the server.");
        }
        return new FileResource(file, document.getOriginalName(), document.getFileType(), document.getTitle());
    }

    // ------------------------------------------------------------------ access checks (single source of truth)

    public void assertCanManage(CourseDocument document) {
        LoginUser actor = UserContext.require();
        if (actor.isAdmin() || actor.id().equals(document.getUploaderId())) {
            return;
        }
        throw BizException.forbidden("You can only manage documents you uploaded.");
    }

    public void assertCanRead(CourseDocument document) {
        if (Visibility.PUBLIC.name().equals(document.getVisibility())) {
            return;
        }
        LoginUser actor = UserContext.require();
        if (actor.isAdmin() || actor.id().equals(document.getUploaderId())) {
            return;
        }
        throw BizException.forbidden("You do not have access to this private document.");
    }

    // ------------------------------------------------------------------ scheduling

    private void scheduleIndex(Long documentId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submitIndexJob(documentId);
                }
            });
        } else {
            submitIndexJob(documentId);
        }
    }

    private void submitIndexJob(Long documentId) {
        try {
            indexExecutor.execute(() -> indexService.indexDocument(documentId));
        } catch (RuntimeException e) {
            log.warn("Indexer rejected document {}: {}", documentId, e.getMessage());
            markBusyFailed(documentId);
        }
    }

    private void markBusyFailed(Long documentId) {
        CourseDocument document = documentMapper.selectById(documentId);
        if (document == null) {
            return;
        }
        documentMapper.update(null, new LambdaUpdateWrapper<CourseDocument>()
                .eq(CourseDocument::getId, documentId)
                .set(CourseDocument::getStatus, DocStatus.FAILED.name())
                .set(CourseDocument::getParseError, "Indexer busy, retry later")
                .set(CourseDocument::getChunkCount, 0));
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", document.getStatus());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", DocStatus.FAILED.name());
        after.put("parseError", "Indexer busy, retry later");
        auditService.log(document.getUploaderId(), AuditModule.DOCUMENT, AuditAction.INDEX_FAILED,
                documentId, before, after);
    }

    // ------------------------------------------------------------------ helpers

    private CourseDocument requireDocument(Long id) {
        if (id == null) {
            throw BizException.badRequest("Document id is required.");
        }
        CourseDocument document = documentMapper.selectById(id);
        if (document == null) {
            throw BizException.notFound("Document not found.");
        }
        return document;
    }

    private Course requireCourse(Long courseId) {
        if (courseId == null) {
            throw BizException.badRequest("Course is required.");
        }
        Course course = courseMapper.selectById(courseId);
        if (course == null) {
            throw BizException.notFound("Course not found.");
        }
        return course;
    }

    private String parseVisibility(String visibility) {
        if (visibility == null || visibility.isBlank()) {
            return Visibility.PUBLIC.name();
        }
        Visibility parsed = Visibility.parse(visibility);
        if (parsed == null) {
            throw BizException.badRequest("Visibility must be PUBLIC or PRIVATE.");
        }
        return parsed.name();
    }

    private String resolveTitle(String title, String originalName) {
        if (title != null && !title.isBlank()) {
            String trimmed = title.trim();
            if (trimmed.length() > 200) {
                throw BizException.badRequest("Title must be at most 200 characters.");
            }
            return trimmed;
        }
        String base = originalName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) {
            base = base.substring(0, dot);
        }
        base = base.trim();
        if (base.isEmpty()) {
            base = "Untitled";
        }
        return base.length() > 200 ? base.substring(0, 200) : base;
    }

    private String sanitizeFileName(String originalFilename) {
        String name = originalFilename == null ? "" : originalFilename;
        name = name.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = CONTROL_CHARS.matcher(name).replaceAll("").trim();
        if (name.isEmpty()) {
            name = "document";
        }
        if (name.length() > 200) {
            int dot = name.lastIndexOf('.');
            String ext = dot > 0 && name.length() - dot <= 12 ? name.substring(dot) : "";
            name = name.substring(0, Math.max(1, 200 - ext.length())) + ext;
        }
        return name;
    }

    private String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase();
    }

    /** Extension allowlist is checked first; these signatures reject renamed binaries. */
    private boolean matchesMagic(String ext, byte[] bytes) {
        return switch (ext) {
            case "pdf" -> bytes.length >= 5
                    && "%PDF-".equals(new String(bytes, 0, 5, StandardCharsets.ISO_8859_1));
            case "docx" -> hasWordDocument(bytes);
            case "txt", "md" -> looksLikeText(bytes);
            default -> false;
        };
    }

    private boolean hasWordDocument(byte[] bytes) {
        if (bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K') {
            return false;
        }
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if ("word/document.xml".equals(entry.getName())) {
                    return true;
                }
            }
        } catch (IOException e) {
            return false;
        }
        return false;
    }

    private boolean looksLikeText(byte[] bytes) {
        if (bytes.length >= 4 && (bytes[0] & 0xFF) == 0xD0 && (bytes[1] & 0xFF) == 0xCF
                && (bytes[2] & 0xFF) == 0x11 && (bytes[3] & 0xFF) == 0xE0) {
            return false;
        }
        if (bytes.length >= 5 && "%PDF-".equals(new String(bytes, 0, 5, StandardCharsets.ISO_8859_1))) {
            return false;
        }
        if (bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4) {
            return false;
        }
        int limit = Math.min(bytes.length, 8192);
        for (int i = 0; i < limit; i++) {
            if (bytes[i] == 0) {
                return false;
            }
        }
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes));
            return true;
        } catch (CharacterCodingException e) {
            try {
                Charset.forName("GBK").newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes));
                return true;
            } catch (CharacterCodingException ex) {
                return false;
            }
        }
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private Path uploadRoot() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    private Path resolveStoredPath(String storedPath) {
        Path root = uploadRoot();
        Path file = root.resolve(storedPath).normalize();
        if (!file.startsWith(root)) {
            throw BizException.badRequest("Invalid stored file path.");
        }
        return file;
    }

    private void deleteFileAfterCommit(Path file) {
        Runnable delete = () -> deleteQuietly(file);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete.run();
                }
            });
        } else {
            delete.run();
        }
    }

    private void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete stored file {}: {}", file, e.getMessage());
        }
    }

    private ChunkVO toChunkVo(DocChunk chunk) {
        ChunkVO vo = new ChunkVO();
        vo.setId(chunk.getId());
        vo.setDocumentId(chunk.getDocumentId());
        vo.setChunkIndex(chunk.getChunkIndex());
        vo.setPageNo(chunk.getPageNo());
        vo.setHeading(chunk.getHeading());
        vo.setContent(chunk.getContent());
        vo.setCharCount(chunk.getCharCount());
        return vo;
    }

    private Map<String, Object> snapshot(CourseDocument document) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", document.getId());
        map.put("courseId", document.getCourseId());
        map.put("uploaderId", document.getUploaderId());
        map.put("title", document.getTitle());
        map.put("originalName", document.getOriginalName());
        map.put("fileType", document.getFileType());
        map.put("sizeBytes", document.getSizeBytes());
        map.put("pageCount", document.getPageCount());
        map.put("status", document.getStatus());
        map.put("parseError", document.getParseError());
        map.put("chunkCount", document.getChunkCount());
        map.put("visibility", document.getVisibility());
        map.put("checksum", document.getChecksum());
        return map;
    }

    public record FileResource(Path path, String originalName, String fileType, String title) {
    }
}
