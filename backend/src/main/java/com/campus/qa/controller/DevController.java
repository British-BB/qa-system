package com.campus.qa.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.qa.common.BizException;
import com.campus.qa.common.R;
import com.campus.qa.common.Role;
import com.campus.qa.common.UserContext;
import com.campus.qa.entity.Course;
import com.campus.qa.mapper.CourseMapper;
import com.campus.qa.security.RequireRole;
import com.campus.qa.service.DocumentService;
import com.campus.qa.vo.UploadResponseVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Demo helper that exists only with the "demo" Spring profile. It indexes the files in
 * samples/ so a demo never depends on a manual upload. The caller must be an administrator.
 */
@RestController
@RequestMapping("/api/dev")
@Profile("demo")
@RequiredArgsConstructor
public class DevController {

    private final DocumentService documentService;
    private final CourseMapper courseMapper;

    @Value("${app.samples-dir:../samples}")
    private String samplesDir;

    @PostMapping("/index-samples")
    @RequireRole(Role.ADMIN)
    public R<Map<String, Object>> indexSamples() throws IOException {
        Path directory = resolveSamplesDir();
        List<Map<String, Object>> documents = new ArrayList<>();
        int duplicated = 0;
        int skipped = 0;
        List<Path> files;
        try (Stream<Path> stream = Files.list(directory)) {
            files = stream.filter(Files::isRegularFile)
                    .filter(path -> !path.getFileName().toString().startsWith("."))
                    .sorted()
                    .toList();
        }
        for (Path file : files) {
            String fileName = file.getFileName().toString();
            String courseCode = courseCodeFor(fileName);
            if (courseCode == null) {
                skipped++;
                continue;
            }
            Course course = courseMapper.selectOne(new LambdaQueryWrapper<Course>().eq(Course::getCode, courseCode));
            if (course == null) {
                skipped++;
                continue;
            }
            UploadResponseVO result = documentService.importSample(file, course.getId(), UserContext.require());
            if (result.isDuplicated()) {
                duplicated++;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("documentId", result.getDocumentId());
            item.put("title", result.getTitle());
            item.put("course", course.getName());
            item.put("status", result.getStatus());
            item.put("duplicated", result.isDuplicated());
            documents.add(item);
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("total", documents.size());
        response.put("duplicated", duplicated);
        response.put("skipped", skipped);
        response.put("documents", documents);
        return R.ok(response);
    }

    private String courseCodeFor(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.startsWith("database")) {
            return "CS301";
        }
        if (lower.startsWith("operating-system") || lower.startsWith("data-structures")) {
            return "CS204";
        }
        return null;
    }

    private Path resolveSamplesDir() {
        List<String> candidates = new ArrayList<>();
        if (samplesDir != null && !samplesDir.isBlank()) {
            candidates.add(samplesDir);
        }
        candidates.add("samples");
        candidates.add("../samples");
        for (String candidate : candidates) {
            Path path = Paths.get(candidate).toAbsolutePath().normalize();
            if (Files.isDirectory(path)) {
                return path;
            }
        }
        throw BizException.badRequest("Samples folder not found. Set app.samples-dir or start the backend "
                + "from the backend/ directory.");
    }
}
