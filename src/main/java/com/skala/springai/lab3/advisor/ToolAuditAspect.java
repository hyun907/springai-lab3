package com.skala.springai.lab3.advisor;

import java.util.Arrays;
import java.util.stream.Collectors;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * 도구 호출 하나하나를 감싼다. Advisor 가 아니라 AOP 인 이유가 있다.
 *
 * <p>Advisor 는 가장 안쪽(900)에 있어도 "모델 왕복 한 덩어리"만 본다. 그 안에서 도구가
 * 몇 번 불렸는지는 보이지 않는다. 도구 호출은 모델 1차 응답과 2차 호출 <b>사이</b>에
 * 일어나기 때문이다. 그래서 도구 단위 감사는 여기서 한다.
 *
 * <p>도구마다 로깅 코드를 넣으면 반드시 빠뜨리는 곳이 생긴다(교재 305쪽).
 * {@code @Tool} 을 새로 만들어도 여기에 자동으로 걸린다.
 *
 * <p>인자에 개인정보가 들어올 수 있다 — 로그에 남기기 전에 마스킹한다.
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
        String tool = joinPoint.getSignature().getName();
        String user = 사용자(joinPoint);
        String args = 인자(joinPoint);
        long started = System.nanoTime();

        try {
            Object result = joinPoint.proceed();
            audit.info("tool={} user={} args={} status=OK elapsedMs={}",
                    tool, user, args, (System.nanoTime() - started) / 1_000_000);
            count(tool, "ok");
            return result;

        } catch (Throwable e) {
            audit.error("tool={} user={} args={} status=FAIL error={}", tool, user, args, e.toString());
            count(tool, "fail");
            throw e;
        }
    }

    /** ToolContext 는 인자 목록에서 빼고 따로 뽑는다 — 객체 주소를 찍어 봐야 읽을 수 없다. */
    private String 인자(ProceedingJoinPoint joinPoint) {
        return mask(Arrays.stream(joinPoint.getArgs())
                .filter(a -> !(a instanceof ToolContext))
                .map(String::valueOf)
                .collect(Collectors.joining(", ", "[", "]")));
    }

    /** 누가 불렀는가 — 교재 299쪽은 도구명·인자·사용자·결과가 남기를 요구한다. */
    private String 사용자(ProceedingJoinPoint joinPoint) {
        return Arrays.stream(joinPoint.getArgs())
                .filter(ToolContext.class::isInstance)
                .map(a -> String.valueOf(((ToolContext) a).getContext().get("userId")))
                .findFirst()
                .orElse("-");
    }

    /** 교재 303쪽의 셋째 지표. 확인: /actuator/metrics/ai.tool.calls?tag=result:fail */
    private void count(String tool, String result) {
        registry.counter("ai.tool.calls", "tool", tool, "result", result).increment();
    }

    private String mask(String raw) {
        return raw
                .replaceAll("\\d{6}-\\d{7}", "******-*******")                     // 주민등록번호
                .replaceAll("\\d{4}-\\d{4}-\\d{4}-\\d{4}", "****-****-****-****")  // 카드번호
                .replaceAll("[\\w.+-]+@[\\w-]+\\.[\\w.]+", "***@***");             // 이메일
    }
}
