package com.skala.springai.lab3.advisor;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Component;

import reactor.core.publisher.Flux;

/**
 * 교재 301쪽의 AuditAdvisor — 체인 가장 바깥(order 0)에서 요청 하나를 통째로 기록한다.
 *
 * <p>traceId 로 한 요청을 처음부터 끝까지 따라갈 수 있다(교재 303쪽).
 *
 * <p>질문은 앞 40자만 남긴다. 원문을 통째로 남기면 로그가 개인정보 유출 경로가 된다(교재 291쪽).
 */
@Component
public class AuditAdvisor implements CallAdvisor, StreamAdvisor {

    private static final Logger audit = LoggerFactory.getLogger("AI_AUDIT");

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        String traceId = 시작(request);
        long started = System.nanoTime();

        ChatClientResponse response = chain.nextCall(request);

        audit.info("[{}]   응답 {}ms", traceId, (System.nanoTime() - started) / 1_000_000);
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        String traceId = 시작(request);
        long started = System.nanoTime();

        return chain.nextStream(request)
                .doFinally(signal ->
                        audit.info("[{}]   응답 {}ms(stream)", traceId, (System.nanoTime() - started) / 1_000_000));
    }

    private String 시작(ChatClientRequest request) {
        String traceId = UUID.randomUUID().toString().substring(0, 8);
        var message = request.prompt().getUserMessage();
        String question = message == null || message.getText() == null ? "" : message.getText();

        audit.info("[{}] {} 질문=\"{}\"", traceId,
                request.context().getOrDefault(ChatMemory.CONVERSATION_ID, "-"),
                question.substring(0, Math.min(40, question.length())));
        return traceId;
    }

    @Override
    public String getName() {
        return "audit";
    }

    /** 교재 301쪽 그대로 0 — 가장 바깥이라야 요청 전체가 기록된다. */
    @Override
    public int getOrder() {
        return 0;
    }
}
