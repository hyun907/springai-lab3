package com.skala.springai.lab3;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 실습 파라미터 — 코드에 상수를 남기지 않는다.
 *
 * <p>특히 {@code similarityThreshold} 는 문서 세트마다 다르다.
 * 샘플 ch11 의 0.6 을 그대로 쓰면 이 문서들에서는 근거가 전부 걸러진다.
 */
@ConfigurationProperties(prefix = "lab3")
public record Lab3Properties(
        int chunkSize,              // 청크 하나의 목표 토큰 수
        int minChunkSizeChars,      // 이보다 짧으면 다음 조각과 붙인다
        int topK,                   // 근거로 가져올 조각 수
        double similarityThreshold, // 이 점수 미만은 근거로 치지 않는다
        int maxMemoryMessages,      // 대화 윈도우 — 최근 N개만 유지
        int maxQuestionLength       // 입력 길이 상한 — 비용 공격 방어(레드팀 #8)
) {
}
