package com.skala.springai.lab3.advisor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SafeGuardAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 완료 기준 6 — 차단이 메모리 저장보다 앞이다.
 *
 * <p>순서는 눈으로 보면 맞는 것 같고, 리뷰에서도 잘 안 잡힌다. 그래서 코드로 못 박는다.
 * 누가 order 숫자를 잘못 바꾸면 여기서 걸린다.
 *
 * <p>모델을 부르지 않는다 — 빈으로 만들어진 Advisor 목록만 검사한다.
 */
@SpringBootTest
class AdvisorOrderTest {

    @Autowired
    private List<Advisor> assistantAdvisors;

    @Test
    @DisplayName("인젝션 차단이 메모리 저장보다 앞이다")
    void 인젝션차단이_메모리보다_앞이다() {
        assertThat(order(PromptInjectionAdvisor.class))
                .isLessThan(order(MessageChatMemoryAdvisor.class));
    }

    @Test
    @DisplayName("민감어 차단이 메모리 저장보다 앞이다")
    void 민감어차단이_메모리보다_앞이다() {
        // 뒤에 두면 걸러야 할 문구가 이미 이력에 저장된 뒤다
        assertThat(order(SafeGuardAdvisor.class))
                .isLessThan(order(MessageChatMemoryAdvisor.class));
    }

    @Test
    @DisplayName("계측이 가장 바깥이다 — 안쪽 전체 시간이 잡혀야 한다")
    void 계측이_가장_바깥이다() {
        int 계측 = order(TokenMeterAdvisor.class);

        assertThat(assistantAdvisors).allSatisfy(a ->
                assertThat(a.getOrder()).isGreaterThanOrEqualTo(계측));
    }

    @Test
    @DisplayName("근거 검색이 메모리보다 안쪽이다 — 맥락이 붙은 질문으로 검색한다")
    void 근거검색이_메모리보다_안쪽이다() {
        assertThat(order(QuestionAnswerAdvisor.class))
                .isGreaterThan(order(MessageChatMemoryAdvisor.class));
    }

    private int order(Class<?> type) {
        return assistantAdvisors.stream()
                .filter(type::isInstance)
                .findFirst()
                .orElseThrow(() -> new AssertionError(type.getSimpleName() + " 가 체인에 없다"))
                .getOrder();
    }
}
