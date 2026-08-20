package com.skala.springai.lab3.advisor;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;
import reactor.core.publisher.Flux;

/**
 * Step 6 — 토큰·지연 계측.
 *
 * <p>보이지 않는 비용은 줄일 수도 없다.
 *
 * <p><b>함정 ㉡</b> — 샘플 코드(ch11)는 {@code CallAdvisor} 만 구현한다.
 * 그러면 스트리밍 호출에서 이 Advisor 가 통째로 빠지고, 지표는 조용히 늘지 않는다.
 * <b>로그가 안 남는 것을 로그로 알 수는 없다.</b> 그래서 여기서는 둘 다 구현한다.
 *
 * <p>실습에서는 {@code StreamAdvisor} 를 잠시 지워 보고 {@code /lab3/chat/stream} 을
 * 호출한 뒤 {@code ai.tokens} 가 늘지 않는 것을 눈으로 확인한다.
 *
 * <p>확인: {@code GET /actuator/metrics/ai.tokens} · {@code /actuator/prometheus}
 */
@Component
public class TokenMeterAdvisor implements CallAdvisor, StreamAdvisor {

    private static final Logger log = LoggerFactory.getLogger(TokenMeterAdvisor.class);

    private final MeterRegistry registry;

    public TokenMeterAdvisor(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        long started = System.nanoTime();
        ChatClientResponse response = chain.nextCall(request);

        recordLatency(started, "call");
        recordTokens(usageOf(response));
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        long started = System.nanoTime();
        // 사용량은 마지막 청크에 실려 온다 — 마지막으로 본 값을 종료 시점에 한 번만 기록한다
        AtomicReference<Usage> lastSeen = new AtomicReference<>();

        return chain.nextStream(request)
                .doOnNext(response -> {
                    Usage usage = usageOf(response);
                    if (usage != null) {
                        lastSeen.set(usage);
                    }
                })
                .doFinally(signal -> {
                    recordLatency(started, "stream");
                    recordTokens(lastSeen.get());
                });
    }

    private void recordLatency(long startedNanos, String phase) {
        registry.timer("ai.latency", "phase", phase)
                .record(System.nanoTime() - startedNanos, TimeUnit.NANOSECONDS);
    }

    private void recordTokens(Usage usage) {
        if (usage == null) {
            return;
        }
        // 태그를 붙여야 나중에 기능별로 쪼개 볼 수 있다
        registry.counter("ai.tokens", "type", "prompt", "feature", "chat")
                .increment(nullSafe(usage.getPromptTokens()));
        registry.counter("ai.tokens", "type", "completion", "feature", "chat")
                .increment(nullSafe(usage.getCompletionTokens()));

        log.debug("토큰 prompt={} completion={}", usage.getPromptTokens(), usage.getCompletionTokens());
    }

    private Usage usageOf(ChatClientResponse response) {
        if (response == null || response.chatResponse() == null
                || response.chatResponse().getMetadata() == null) {
            return null;
        }
        return response.chatResponse().getMetadata().getUsage();
    }

    private double nullSafe(Integer value) {
        return value == null ? 0 : value;
    }

    @Override
    public String getName() {
        return "tokenMeter";
    }

    /** 낮을수록 바깥 — 계측은 바깥쪽에 둬야 안쪽 전체 시간이 잡힌다. */
    @Override
    public int getOrder() {
        return 10;
    }
}
