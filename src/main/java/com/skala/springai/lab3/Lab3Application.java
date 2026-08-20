package com.skala.springai.lab3;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Day 3 실습 — 상담 에이전트.
 *
 * <p>Day 2 의 <b>답변</b>(RAG) 위에 <b>행동</b>(Tool)을 얹는다.
 * 도구 둘 · Advisor 넷 · 지표 셋의 조합이 전부다.
 *
 * <pre>
 *   export OPENAI_API_KEY="sk-..."
 *   ./gradlew bootRun          # http://localhost:8080
 *   http://localhost:8080/swagger-ui.html
 * </pre>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class Lab3Application {

    public static void main(String[] args) {
        SpringApplication.run(Lab3Application.class, args);
    }
}
