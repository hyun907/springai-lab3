package com.skala.springai.lab3;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import reactor.core.publisher.Flux;

/**
 * Step 5 — 상담 흐름. Advisor 체인이 대부분의 일을 하므로 여기 남는 것은 셋뿐이다.
 *
 * <ol>
 *   <li>입력 길이 상한 — 모델을 부르기 <b>전에</b> 끊는다(레드팀 #8 비용 공격)</li>
 *   <li>{@code conversationId} 규칙 — <b>한 곳에서만</b> 만든다</li>
 *   <li>응답 컨텍스트에서 근거 문서를 꺼내 출처로 붙인다</li>
 * </ol>
 */
@Service
public class Lab3ChatService {

    private static final Logger log = LoggerFactory.getLogger(Lab3ChatService.class);

    private final ChatClient assistant;
    private final ChatMemory chatMemory;
    private final Lab3Properties props;

    public Lab3ChatService(@Qualifier("assistantClient") ChatClient assistant,
                           ChatMemory chatMemory,
                           Lab3Properties props) {
        this.assistant = assistant;
        this.chatMemory = chatMemory;
        this.props = props;
    }

    public AnswerDto ask(String question, String userId, String sessionId) {
        String tooLong = lengthGuard(question, userId);
        if (tooLong != null) {
            return new AnswerDto(tooLong, List.of(), sessionId);
        }

        String conversationId = conversationId(userId, sessionId);

        ChatClientResponse response = assistant.prompt()
                .user(question)
                .toolContext(Map.of("userId", userId))   // 모델이 바꿔 부를 수 없는 통로
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                .call()
                .chatClientResponse();                   // 응답 + Advisor 컨텍스트

        return new AnswerDto(textOf(response), sourcesOf(response), sessionId);
    }

    /** 스트리밍 — 첫 글자를 빨리 보여 준다. 계측이 여기서 빠지지 않는지 확인할 것(함정 ㉡). */
    public Flux<String> stream(String question, String userId, String sessionId) {
        String tooLong = lengthGuard(question, userId);
        if (tooLong != null) {
            return Flux.just(tooLong);
        }

        return assistant.prompt()
                .user(question)
                .toolContext(Map.of("userId", userId))
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId(userId, sessionId)))
                .stream()
                .content();
    }

    public List<String> history(String userId, String sessionId) {
        return chatMemory.get(conversationId(userId, sessionId)).stream()
                .map(m -> "%s: %s".formatted(m.getMessageType(), m.getText()))
                .toList();
    }

    public void clearHistory(String userId, String sessionId) {
        chatMemory.clear(conversationId(userId, sessionId));
    }

    /**
     * 대화 ID 규칙 — <b>생성 지점은 여기 하나뿐</b>이다.
     * 규칙이 흩어지면 남의 대화가 섞이는 사고가 난다. 메모리에서 가장 흔하고 가장 늦게 발견되는 버그다.
     *
     * <p>사용자 식별자를 포함하는 이유는 "이 사용자의 대화를 모두 지워 달라" 에 응답하기 위해서다.
     * 설계 시점의 결정이고, 나중에는 못 바꾼다.
     */
    private String conversationId(String userId, String sessionId) {
        return "lab3:%s:%s".formatted(userId, sessionId);
    }

    /** 초장문 입력은 모델에 닿기 전에 끊는다 — 토큰을 한 개도 쓰지 않는다. */
    private String lengthGuard(String question, String userId) {
        if (question != null && question.length() > props.maxQuestionLength()) {
            log.warn("[SAFETY] 입력 길이 초과 by={} length={}", userId, question.length());
            return "질문이 너무 깁니다. %,d자 이내로 줄여 주세요.".formatted(props.maxQuestionLength());
        }
        return null;
    }

    private String textOf(ChatClientResponse response) {
        if (response.chatResponse() == null || response.chatResponse().getResult() == null) {
            return "응답을 생성하지 못했습니다.";
        }
        return response.chatResponse().getResult().getOutput().getText();
    }

    /**
     * 출처는 우리가 꺼내 붙여야 한다.
     * Advisor 가 근거를 프롬프트에 넣어 주지만, 무엇을 넣었는지는 응답 컨텍스트에 담겨 온다.
     */
    @SuppressWarnings("unchecked")
    private List<AnswerDto.Source> sourcesOf(ChatClientResponse response) {
        Object retrieved = response.context().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
        if (!(retrieved instanceof List<?> documents)) {
            return List.of();
        }
        return ((List<Document>) documents).stream()
                .map(d -> new AnswerDto.Source(
                        String.valueOf(d.getMetadata().get("source")),
                        String.valueOf(d.getMetadata().get("version"))))
                .distinct()
                .toList();
    }
}
