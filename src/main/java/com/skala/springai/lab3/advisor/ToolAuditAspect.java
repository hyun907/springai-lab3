package com.skala.springai.lab3.advisor;

import java.util.Arrays;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * Step 4·6 — 도구 호출 감사(AOP) + 계측.
 *
 * <p><b>왜 Advisor 가 아니라 AOP 인가.</b> Advisor 는 요청·응답 한 쌍을 볼 뿐,
 * 그 안에서 도구가 몇 번 어떻게 불렸는지는 못 본다. 완료 기준 7 은
 * "<b>모든 도구 호출</b>을 추적할 수 있다" 이므로 AOP 가 맞는 도구다.
 *
 * <p>도구마다 로깅 코드를 넣으면 반드시 빠뜨리는 곳이 생긴다. 여기에 걸면 빠질 수가 없다.
 *
 * <p><b>주의</b>: 인자에 개인정보가 들어올 수 있다. 운영에서는 마스킹 규칙과
 * 보존 기간을 함께 정하고 시작해야 한다.
 */
@Aspect
@Component
public class ToolAuditAspect {

    private static final Logger audit = LoggerFactory.getLogger("AI_TOOL_AUDIT");

    private final MeterRegistry registry;

    public ToolAuditAspect(MeterRegistry registry) {
        this.registry = registry;
    }

    @Around("@annotation(org.springframework.ai.tool.annotation.Tool)")
    public Object auditToolCall(ProceedingJoinPoint joinPoint) throws Throwable {
        String tool = joinPoint.getSignature().getDeclaringType().getSimpleName()
                + "#" + joinPoint.getSignature().getName();
        String args = mask(Arrays.toString(joinPoint.getArgs()));
        long started = System.nanoTime();

        try {
            Object result = joinPoint.proceed();
            long elapsedMs = (System.nanoTime() - started) / 1_000_000;

            audit.info("tool={} args={} status=OK elapsedMs={}", tool, args, elapsedMs);
            count(tool, "ok");
            return result;

        } catch (Throwable e) {
            audit.error("tool={} args={} status=FAIL error={}", tool, args, e.toString());
            count(tool, "fail");
            throw e;
        }
    }

    /**
     * 세 지표 중 셋째 — 샘플 코드에는 없다.
     * 확인: {@code GET /actuator/metrics/ai.tool.calls?tag=result:fail}
     */
    private void count(String tool, String result) {
        registry.counter("ai.tool.calls", "tool", tool, "result", result).increment();
    }

    /** 아주 단순한 마스킹 예시 — 실제로는 도메인에 맞는 규칙이 필요하다. */
    private String mask(String raw) {
        return raw
                .replaceAll("\\d{6}-\\d{7}", "******-*******")                     // 주민등록번호 형태
                .replaceAll("\\d{4}-\\d{4}-\\d{4}-\\d{4}", "****-****-****-****")  // 카드번호 형태
                .replaceAll("[\\w.+-]+@[\\w-]+\\.[\\w.]+", "***@***");             // 이메일
    }
}
