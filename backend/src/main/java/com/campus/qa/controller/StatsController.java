package com.campus.qa.controller;

import com.alibaba.excel.EasyExcel;
import com.campus.qa.common.R;
import com.campus.qa.common.Role;
import com.campus.qa.common.UserContext;
import com.campus.qa.security.RequireRole;
import com.campus.qa.service.QaService;
import com.campus.qa.service.StatsService;
import com.campus.qa.vo.ExportRow;
import com.campus.qa.vo.QaHistoryDetailVO;
import com.campus.qa.vo.StatsOverviewVO;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
@RequireRole({Role.INSTRUCTOR, Role.ADMIN})
public class StatsController {

    private final StatsService statsService;
    private final QaService qaService;

    @GetMapping("/overview")
    public R<StatsOverviewVO> overview(@RequestParam(required = false) Long courseId,
                                       @RequestParam(required = false) String from,
                                       @RequestParam(required = false) String to) {
        return R.ok(statsService.overview(courseId, from, to, UserContext.require()));
    }

    /** A top question opens the passages that were originally shown (instructor/admin scope). */
    @GetMapping("/queries/{logId}")
    public R<QaHistoryDetailVO> queryDetail(@PathVariable Long logId) {
        return R.ok(qaService.detailForStats(logId, UserContext.require()));
    }

    @GetMapping("/queries/export")
    public void exportQueries(@RequestParam(required = false) Long courseId,
                              @RequestParam(required = false) String from,
                              @RequestParam(required = false) String to,
                              HttpServletResponse response) throws IOException {
        List<ExportRow> rows = statsService.exportRows(courseId, from, to, UserContext.require());
        String filename = "qa-queries-" + LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".xlsx";
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString());
        EasyExcel.write(response.getOutputStream(), ExportRow.class)
                .sheet("Queries")
                .doWrite(rows);
    }
}
