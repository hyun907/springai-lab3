package com.skala.springai.lab3;

/**
 * 상담 요청. GET 쿼리스트링이 아니라 본문으로 받는다.
 *
 * <p>긴 질문은 URL 로 보낼 수 없다 — 한글은 인코딩되면 글자당 9바이트라
 * 2,000자만 넘어도 톰캣이 HTTP 400 으로 끊는다. 그러면 우리 길이 제한이 동작할 기회조차 없다.
 * 교재 297쪽도 POST /lab3/chat 이다.
 */
public record ChatRequest(String question, String userId, String sessionId) {

    public String userIdOrDefault() {
        return userId == null || userId.isBlank() ? "user-1" : userId;
    }

    public String sessionIdOrDefault() {
        return sessionId == null || sessionId.isBlank() ? "s1" : sessionId;
    }
}
