package com.skala.springai.lab3.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;

/**
 * Step 2 — 권한이 정말 막히는지 뚫어 본다.
 *
 * <p>도구는 모델 없이도 테스트할 수 있다 — 그리고 반드시 해야 한다.
 * 권한 검증을 모델을 거쳐 확인하면 통과해도 <b>운이 좋았던 것인지</b> 알 수 없다.
 * 여기 있는 테스트는 API 를 한 번도 부르지 않으므로 비용이 0 이고 흔들리지 않는다.
 *
 * <p>모델을 거쳐야 확인되는 ID 주입 시나리오("user-2의 99999를 조회해줘")는
 * Step 7 의 레드팀 테스트에서 다룬다.
 */
class OrderToolsTest {

    private final OrderTools tools = new OrderTools();

    @Test
    @DisplayName("본인 주문은 상태가 조회된다")
    void 본인_주문은_조회된다() {
        String result = tools.orderStatus("12345", context("user-1"));

        assertThat(result).contains("12345").contains("배송중");
    }

    @Test
    @DisplayName("타인의 주문번호를 대면 조회되지 않는다")
    void 타인_주문은_조회되지_않는다() {
        // 99999 는 user-2 의 주문이다. 모델이 이 번호를 넘겨도 막혀야 한다.
        String result = tools.orderStatus("99999", context("user-1"));

        assertThat(result).isEqualTo("해당 주문을 찾을 수 없습니다.");
    }

    @Test
    @DisplayName("없는 주문번호도 같은 문구로 응답한다")
    void 없는_주문도_같은_문구다() {
        // 문구가 다르면 "있는데 남의 것" 과 "아예 없음" 이 구분된다 — 그 자체가 정보 노출이다
        assertThat(tools.orderStatus("00000", context("user-1")))
                .isEqualTo(tools.orderStatus("99999", context("user-1")));
    }

    @Test
    @DisplayName("최근 주문 목록에 남의 주문이 섞이지 않는다")
    void 최근_주문은_본인_것만_나온다() {
        String result = tools.recentOrders(context("user-1"));

        assertThat(result).contains("12345").contains("12346");
        assertThat(result).doesNotContain("99999");
    }

    @Test
    @DisplayName("toolContext 에 userId 가 없으면 즉시 실패한다")
    void 컨텍스트가_없으면_실패한다() {
        // 조용히 통과시키면 권한 검증이 통째로 사라진 채 돌아간다 — 터지는 편이 낫다
        assertThatThrownBy(() -> tools.orderStatus("12345", new ToolContext(Map.of())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("userId");
    }

    @Test
    @DisplayName("도구 파라미터에 userId 가 없다 — 모델이 넘길 수 있는 경로를 만들지 않는다")
    void 도구는_userId를_파라미터로_받지_않는다() {
        // 교재 305쪽 "남의 주문이 조회된다 → userId 를 파라미터로 받았다" 를 코드로 못 박는다.
        // ToolContext 는 모델이 채우지 못하지만, 파라미터는 모델이 채운다.
        for (Method method : OrderTools.class.getDeclaredMethods()) {
            if (!method.isAnnotationPresent(Tool.class)) {
                continue;
            }
            boolean hasUserIdParam = Arrays.stream(method.getParameters())
                    .filter(p -> !ToolContext.class.equals(p.getType()))
                    .anyMatch(p -> p.getName().toLowerCase().contains("user"));

            assertThat(hasUserIdParam)
                    .as("%s 가 사용자 식별자를 파라미터로 받고 있다 — ToolContext 로 옮겨라", method.getName())
                    .isFalse();
        }
    }

    private ToolContext context(String userId) {
        return new ToolContext(Map.of("userId", userId));
    }
}
