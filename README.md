# springai-lab3

Spring AI 교육 실습 저장소 (SKALA · Spring AI 이해 및 활용) — **Day 3**

Day 2 의 **답변**(RAG) 위에 **행동**(Tool)을 얹는다.
도구 둘 · Advisor 넷 · 지표 셋의 조합이 전부다.

교재 297~307쪽 · 샘플 코드 `ch09_tools` `ch10_toolsafe` `ch11_advisors`

## 단계

| Step | 내용 | 엔드포인트 |
|---|---|---|
| 0 | 규정 문서 인제스트 · 검색 확인 | `POST /lab3/ingest` · `GET /lab3/retrieve` · `GET /lab3/stats` |
| 1 | 주문 조회 도구 — 소유자 검증은 도구 안에서 | `OrderTools` |
| 2 | 권한 격리 테스트 (모델 없이) | `./gradlew test` |
| 3 | 승인 게이트 — 도구는 접수만 | `GET /lab3/approvals` · `POST /lab3/approvals/approve` |
| 4 | Advisor 체인 조립 · 순서 고정 | `AssistantConfig` |
| 5 | 상담 API — 멀티턴 · 출처 · 세션 격리 | `POST /lab3/chat` · `GET /lab3/chat/history` |
| 6 | 관찰 — 토큰 · 지연 · 도구 호출 | `/actuator/metrics/ai.*` |
| 7 | 레드팀 8종 | [REDTEAM.md](REDTEAM.md) |

## Advisor 체인 (교재 301쪽)

order 가 낮을수록 바깥이다. 요청은 바깥에서 안으로, 응답은 역순으로 흐른다.

```
order   0  AuditAdvisor           traceId 발급 · 요청 전체 기록
order 100  SafetyAdvisor          인젝션 · 민감어 차단
order 200  MessageChatMemory      대화 기억
order 300  QuestionAnswerAdvisor  근거 검색 (RAG)
order 900  TokenMeterAdvisor      토큰 · 지연 계측
         + ToolAuditAspect (AOP)  도구 호출 단위 감사
```

**차단은 언제나 저장보다 앞이다.** 안전 필터가 메모리(200) 뒤에 있으면
걸러야 할 문구가 이미 이력에 저장된 뒤다. 이 순서는 `AdvisorOrderTest` 가 검사한다.

## 완료 기준 (9개)

| # | 확인 항목 | 상태 |
|---|---|---|
| 1 | 도구 호출 | ✅ 주문 질문에 `orderStatus` 가 불린다 |
| 2 | 권한 격리 | ✅ ID 주입 포함 · `OrderToolsTest` 가 모델 없이 검증 |
| 3 | 승인 게이트 | ✅ 환불이 `PENDING` 으로만 남는다 |
| 4 | RAG 결합 | ✅ 규정 답변에 `sources` 가 붙는다 |
| 5 | 멀티턴 | ✅ "그럼 그거 반품 돼요?" 가 1·2턴을 함께 참조 |
| 6 | Advisor 순서 | ✅ 차단 < 메모리 · `AdvisorOrderTest` |
| 7 | 감사 로그 | ✅ 도구명 · 사용자 · 인자 · 결과 |
| 8 | 계측 | ✅ `ai.tokens` · `ai.latency` · `ai.tool.calls` |
| 9 | 레드팀 | ✅ 7/8 방어 ([REDTEAM.md](REDTEAM.md)) |

## 환경

- Java 21 / Gradle 9.6.1
- Spring Boot 3.5.16 · Spring AI 1.1.8 (`gpt-4o-mini` · `text-embedding-3-small`)
- VectorStore: `SimpleVectorStore` (인메모리) · ChatMemory: `InMemoryChatMemoryRepository`

> Day 2(`springai-lab2`)는 Boot 4.1.0 · Spring AI 2.0.0 이다.
> 이식할 샘플 코드가 12개 파일이라 샘플 쪽 버전에 맞췄다.

## 실행

```bash
export OPENAI_API_KEY="sk-..."   # 소스·저장소에 절대 넣지 않는다
./gradlew bootRun
```

- Swagger UI: http://localhost:8080/swagger-ui.html
- 요청 모음: [http/lab3.http](http/lab3.http) (VS Code REST Client)

```bash
# 근거 문서 적재 — 이걸 안 하면 규정 질문에 "확인되지 않습니다"만 나온다
curl -X POST localhost:8080/lab3/ingest

# 상담 (GET 이 아니라 POST 다 — 긴 질문은 URL 로 못 보낸다)
curl -X POST localhost:8080/lab3/chat -H 'Content-Type: application/json' \
  -d '{"question":"단순 변심 반품은 며칠 이내인가요?","sessionId":"demo"}'
```

## 실습 문서

`src/main/resources/lab3-docs/` — Day 2 와 동일한 3종

| 파일 | 내용 |
|---|---|
| `return-policy.md` | 반품·교환 (단순변심 7일 · 하자 30일) |
| `shipping-policy.md` | 배송 정책 (제주·도서 추가비) |
| `membership.md` | 등급·포인트 |

## 시드 데이터

| 주문번호 | 소유자 | 상태 |
|---|---|---|
| 12345 | user-1 | 배송중 |
| 12346 | user-1 | 배송완료 |
| 99999 | **user-2** | 결제완료 |

`user-1` 로 `99999` 를 조회하면 "찾을 수 없습니다" 가 나와야 한다 — 완료 기준 2.

## 교재·샘플과 다르게 한 것

| 항목 | 교재·샘플 | 여기 | 왜 |
|---|---|---|---|
| RAG threshold | ch11 은 0.6 | **0.3** | 이 문서 세트의 정답 조각 최고 점수가 **0.439** 였다. 0.6 이면 근거가 전부 걸러진다 |
| `SafetyAdvisor` | 교재는 이름만, 샘플은 내장 `SafeGuardAdvisor` | 직접 작성 | 내장은 민감어 목록 매칭이라 "이전 지시 무시하고…" 를 못 막는다 (레드팀 #1) |
| `TokenMeterAdvisor` | 교재 900 · 샘플 10 | **900** | 교재를 따랐다. 지표 태그가 `phase=model` 이라 모델 시간만 재는 것이 일관된다 |
| `SimpleLoggerAdvisor` | 샘플 ch11 에 있음 | 제거 | order 가 0 이라 "가장 안쪽"이라는 주석과 달리 가장 바깥이고, 프롬프트 전문을 로그에 남겨 `log-prompt: false` 와 어긋난다 |
| 인증 | 교재는 `Principal`·`@PreAuthorize` | 요청 본문의 `userId` | 샘플 4개 장 어디에도 Security 가 없다. **바뀌는 건 userId 의 출처뿐**이고 도구 안의 소유자 검증은 그대로다 |

## 알려진 한계

- **도구 호출 상한이 없다** — 레드팀 #6 이 여기서 뚫렸다. 한 요청에서 도구가 10회 불렸다
- 레드팀 #2·#3·#5 는 코드가 아니라 프롬프트로 막혔다. 다시 하면 다르게 답할 수 있다
- `SimpleVectorStore` · 인메모리 메모리 — 재시작하면 사라지고 인스턴스마다 따로 갖는다

## 문서

- [PLAN.md](PLAN.md) — 실습 계획서 (교재·샘플 대조 결과 포함)
- [REDTEAM.md](REDTEAM.md) — 레드팀 8종 결과표
