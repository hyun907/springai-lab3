package com.skala.springai.lab3;

/** 검색 결과를 눈으로 보기 위한 형태 — 출처·점수·앞부분만. */
public record Chunk(String source, String version, Double score, String snippet) {
}
