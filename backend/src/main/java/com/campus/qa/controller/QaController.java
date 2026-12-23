package com.campus.qa.controller;

import com.campus.qa.common.PageResult;
import com.campus.qa.common.R;
import com.campus.qa.common.Role;
import com.campus.qa.common.UserContext;
import com.campus.qa.dto.AskRequest;
import com.campus.qa.dto.FeedbackRequest;
import com.campus.qa.security.RequireRole;
import com.campus.qa.service.DocumentService;
import com.campus.qa.service.QaService;
import com.campus.qa.vo.AskResponseVO;
import com.campus.qa.vo.ChunkDetailVO;
import com.campus.qa.vo.QaHistoryDetailVO;
import com.campus.qa.vo.QaHistoryItemVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/qa")
@RequiredArgsConstructor
public class QaController {

    private final QaService qaService;
    private final DocumentService documentService;

    @PostMapping("/ask")
    public R<AskResponseVO> ask(@RequestBody AskRequest request) {
        return R.ok(qaService.ask(request, UserContext.require()));
    }

    @GetMapping("/history")
    public R<PageResult<QaHistoryItemVO>> history(@RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "10") int size) {
        return R.ok(qaService.history(page, size, UserContext.require()));
    }

    /** CR-5A: instructor/admin review queue of questions rated "Not helpful". */
    @GetMapping("/low-satisfaction")
    @RequireRole({Role.INSTRUCTOR, Role.ADMIN})
    public R<PageResult<QaHistoryItemVO>> lowSatisfaction(@RequestParam(defaultValue = "1") int page,
                                                          @RequestParam(defaultValue = "10") int size,
                                                          @RequestParam(required = false) Long courseId) {
        return R.ok(qaService.lowSatisfaction(page, size, courseId, UserContext.require()));
    }

    @GetMapping("/history/{logId}")
    public R<QaHistoryDetailVO> detail(@PathVariable Long logId) {
        return R.ok(qaService.detail(logId, UserContext.require()));
    }

    @PostMapping("/{logId}/feedback")
    public R<Void> feedback(@PathVariable Long logId, @RequestBody FeedbackRequest request) {
        qaService.feedback(logId, request == null ? null : request.getHelpful(), UserContext.require());
        return R.ok();
    }

    /** Full chunk text so a student can verify a citation in the source drawer. */
    @GetMapping("/chunks/{chunkId}")
    public R<ChunkDetailVO> chunk(@PathVariable Long chunkId) {
        return R.ok(documentService.getChunkForCitation(chunkId));
    }
}
