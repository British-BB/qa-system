package com.campus.qa.controller;

import com.campus.qa.common.PageResult;
import com.campus.qa.common.R;
import com.campus.qa.common.Role;
import com.campus.qa.common.UserContext;
import com.campus.qa.dto.VisibilityRequest;
import com.campus.qa.security.RequireRole;
import com.campus.qa.service.DocumentService;
import com.campus.qa.vo.ChunkVO;
import com.campus.qa.vo.DocumentVO;
import com.campus.qa.vo.UploadResponseVO;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequireRole({Role.INSTRUCTOR, Role.ADMIN})
    public R<UploadResponseVO> upload(@RequestParam("file") MultipartFile file,
                                      @RequestParam("courseId") Long courseId,
                                      @RequestParam(value = "title", required = false) String title,
                                      @RequestParam(value = "visibility", required = false, defaultValue = "PUBLIC")
                                      String visibility) {
        return R.ok(documentService.upload(file, courseId, title, visibility, UserContext.require()));
    }

    @GetMapping
    @RequireRole({Role.INSTRUCTOR, Role.ADMIN})
    public R<PageResult<DocumentVO>> page(@RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(required = false) Long courseId,
                                          @RequestParam(required = false) Long uploaderId,
                                          @RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "10") int size) {
        return R.ok(documentService.page(keyword, status, courseId, uploaderId, page, size,
                UserContext.require()));
    }

    @GetMapping("/{id}")
    public R<DocumentVO> get(@PathVariable Long id) {
        return R.ok(documentService.get(id));
    }

    @PutMapping("/{id}/visibility")
    @RequireRole({Role.INSTRUCTOR, Role.ADMIN})
    public R<DocumentVO> updateVisibility(@PathVariable Long id, @RequestBody VisibilityRequest request) {
        return R.ok(documentService.updateVisibility(id,
                request == null ? null : request.getVisibility(), UserContext.require()));
    }

    @PostMapping("/{id}/reindex")
    @RequireRole({Role.INSTRUCTOR, Role.ADMIN})
    public R<DocumentVO> reindex(@PathVariable Long id) {
        return R.ok(documentService.reindex(id, UserContext.require()));
    }

    @DeleteMapping("/{id}")
    @RequireRole({Role.INSTRUCTOR, Role.ADMIN})
    public R<Void> delete(@PathVariable Long id) {
        documentService.delete(id, UserContext.require());
        return R.ok();
    }

    @GetMapping("/{id}/chunks")
    @RequireRole({Role.INSTRUCTOR, Role.ADMIN})
    public R<PageResult<ChunkVO>> chunks(@PathVariable Long id,
                                         @RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "10") int size) {
        return R.ok(documentService.chunks(id, page, size, UserContext.require()));
    }

    /** Streams the stored file: inline for PDF/TXT/MD (preview), attachment for DOCX. */
    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> file(@PathVariable Long id,
                                         @RequestParam(value = "download", required = false,
                                                 defaultValue = "false") boolean download) throws IOException {
        DocumentService.FileResource resource = documentService.getFile(id);
        MediaType mediaType = switch (resource.fileType()) {
            case "pdf" -> MediaType.APPLICATION_PDF;
            case "txt", "md" -> new MediaType("text", "plain", StandardCharsets.UTF_8);
            case "docx" -> MediaType.parseMediaType(
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
            default -> MediaType.APPLICATION_OCTET_STREAM;
        };
        boolean attachment = download || "docx".equals(resource.fileType());
        ContentDisposition.Builder builder = attachment ? ContentDisposition.attachment()
                : ContentDisposition.inline();
        ContentDisposition disposition = builder
                .filename(resource.originalName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentLength(resource.path().toFile().length())
                .body(new FileSystemResource(resource.path()));
    }
}
