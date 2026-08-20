package com.skala.springai.lab3;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RestController;

import com.skala.springai.lab3.tools.ApprovalTools;

import reactor.core.publisher.Flux;

/**
 * Day 3 실습 엔드포인트. Step 이 진행되면서 여기에 하나씩 추가된다.
 *
 * <p>Step 0 — 근거 문서를 넣고, 무엇이 들어갔는지 눈으로 확인한다.
 * <p>Step 3 — 담당자용 승인 API. <b>모델이 닿을 수 없는 경로</b>에 둔다.
 */
@RestController
@RequestMapping("/lab3")
public class Lab3Controller {

    private final Lab3IngestService ingestService;
    private final VectorStore vectorStore;
    private final ApprovalTools approvalTools;
    private final Lab3ChatService chatService;

    public Lab3Controller(Lab3IngestService ingestService, VectorStore vectorStore,
                          ApprovalTools approvalTools, Lab3ChatService chatService) {
        this.ingestService = ingestService;
        this.vectorStore = vectorStore;
        this.approvalTools = approvalTools;
        this.chatService = chatService;
    }

    // ── Step 5 — 상담 ─────────────────────────────────────────

    @GetMapping("/chat")
    public AnswerDto chat(@RequestParam String q,
                          @RequestParam(defaultValue = "user-1") String userId,
                          @RequestParam(defaultValue = "s1") String sessionId) {
        return chatService.ask(q, userId, sessionId);
    }

    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestParam String q,
                               @RequestParam(defaultValue = "user-1") String userId,
                               @RequestParam(defaultValue = "s1") String sessionId) {
        return chatService.stream(q, userId, sessionId);
    }

    /** 실습 ㉠ 확인용 — 차단이 메모리보다 뒤에 있으면 막았어야 할 문장이 여기 남는다. */
    @GetMapping("/chat/history")
    public List<String> history(@RequestParam(defaultValue = "user-1") String userId,
                                @RequestParam(defaultValue = "s1") String sessionId) {
        return chatService.history(userId, sessionId);
    }

    @DeleteMapping("/chat/history")
    public Map<String, String> clearHistory(@RequestParam(defaultValue = "user-1") String userId,
                                            @RequestParam(defaultValue = "s1") String sessionId) {
        chatService.clearHistory(userId, sessionId);
        return Map.of("status", "cleared", "sessionId", sessionId);
    }

    /** 이걸 안 하면 나중에 규정 질문에 "확인되지 않습니다" 만 나온다. */
    @PostMapping("/ingest")
    public List<IngestResult> ingest(@RequestParam(defaultValue = "v1") String version) {
        return ingestService.ingestAll(version);
    }

    /**
     * 무엇이 들어갔는지 눈으로 본다 — threshold 를 정하는 근거가 여기 있다.
     * 점수 분포를 보려는 것이므로 일부러 걸러내지 않는다.
     */
    @GetMapping("/retrieve")
    public List<Chunk> retrieve(@RequestParam String q,
                                @RequestParam(defaultValue = "5") int topK) {
        return vectorStore.similaritySearch(SearchRequest.builder()
                        .query(q)
                        .topK(topK)
                        .similarityThreshold(0.0)
                        .build()).stream()
                .map(d -> new Chunk(
                        String.valueOf(d.getMetadata().get("source")),
                        String.valueOf(d.getMetadata().get("version")),
                        d.getScore(),
                        d.getText().substring(0, Math.min(160, d.getText().length()))))
                .toList();
    }

    /** 저장소에 실제로 몇 조각이 들어 있나 — 두 번 넣어도 같은지 확인하는 용도. */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        List<Document> all = vectorStore.similaritySearch(SearchRequest.builder()
                .query("전체")
                .topK(1000)
                .similarityThreshold(0.0)
                .build());

        Map<String, Integer> bySource = new TreeMap<>();
        for (Document d : all) {
            bySource.merge(String.valueOf(d.getMetadata().get("source")), 1, Integer::sum);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", all.size());
        result.put("bySource", bySource);
        return result;
    }

    // ── Step 3 — 담당자용(모델이 아니라 사람이 쓰는 API) ──────────

    /** 대기 중인 요청 목록. 도구가 만든 티켓은 전부 여기서 멈춰 있어야 한다. */
    @GetMapping("/approvals")
    public List<ApprovalTools.Approval> pending() {
        return approvalTools.pending();
    }

    /**
     * 실행 버튼은 사람이 누른다. 모델에게는 이 경로를 아예 알려 주지 않는다.
     * 운영에서는 여기에 @PreAuthorize("hasRole('ADMIN')") 가 붙는다.
     */
    @PostMapping("/approvals/approve")
    public ApprovalTools.Approval approve(@RequestParam String id) {
        return approvalTools.approve(id);
    }
}
