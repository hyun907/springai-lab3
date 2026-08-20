package com.skala.springai.lab3;

import java.util.List;

/** 화면이 쓰기 좋게 답변·출처·세션을 나눠 반환한다 — 문자열만 던지지 않는다. */
public record AnswerDto(String answer, List<Source> sources, String sessionId) {

    /** 어느 문서의 몇 버전을 근거로 썼는가. */
    public record Source(String document, String version) {}
}
