# 원복 검증

핵심 동작의 안전장치를 일부러 빼고, 테스트가 실제로 실패하는지 확인한 기록이다. 모두 확인 후 원래 코드로 되돌렸다.

| 뺀 것 | 실패한 테스트 | 결과 |
|---|---|---|
| `Stock`의 `@Version` | `OversellTests.concurrentOrdersSellExactlyTheStock` | 재고 100개에 주문 500건 (초과 판매) |
| `orders(user_id, idempotency_key)` 유니크 제약 | `OrderTests.concurrentRequestsWithSameKeyCreateOneOrder` | 같은 멱등키로 주문이 여러 건 생김 |
| 재고 복구 쿼리의 `version + 1` | `OrderTests.ordersAndCancelsTogetherKeepStockConsistent` | 남은 재고 70개여야 하는데 46개 (차감이 복구를 덮어씀) |
| 주문 행의 비관적 락 (`findForUpdate`의 `@Lock`) | `OrderExpirationTests.schedulersOnSeveralServersRestoreStockOnce` | 재고 20개여야 하는데 69개 (여러 번 복구됨) |
| 위와 같음 | `OrderExpirationTests.expirationWaitsForPaymentInProgress` | 진행 중인 결제를 기다리지 않고 만료 처리됨 |
| 입장 정원 계산에서 이미 입장한 인원 빼기 (`queue-promote.lua`) | `QueueTests.concurrentPromotionsNeverExceedCapacity` | 정원 100명을 넘겨 입장시킴 |
| 결과 미확정 결제가 있으면 새 결제를 막는 검사 (`PaymentTransactions.start`) | `PaymentTests.concurrentRequestsWithDifferentKeysChargeOnce` | 멱등키가 다른 동시 요청이 PG에 여러 번 승인을 요청함 |
| 주문 소유자 확인 (`Order.isOwnedBy`) | `SecurityTests.strangerCannotTouchOthersOrder` | 남의 주문을 취소하거나 결제할 수 있음 |

## 전체 리뷰에서 찾은 문제
실패하는 테스트를 먼저 만들고 고쳤다.

| 문제 | 고치기 전 결과 | 확인하는 테스트 |
|---|---|---|
| 같은 멱등키의 요청이 겹치면, 먼저 끝난 요청이 마지막 재고나 입장 토큰을 써서 나머지가 품절이나 403을 받는다 | 요청 10개 중 1개가 `OUT_OF_STOCK` | `QueueTests.duplicatedRequestsForLastItemAllGetTheSameOrder` |
| 거절된 환불을 다시 요청해도 같은 PG 키를 써서, PG가 처음 거절을 그대로 돌려준다 | 두 번째 환불도 `FAILED` | `PaymentTests.refundAfterDeclineUsesNewKey` |
| 스케줄러 스레드가 하나라, PG 조회가 멈추면 대기열 입장도 멈춘다 | 20초 동안 입장하지 못함 | `PurchaseFlowTests.slowGatewayDoesNotStopTheQueue` |
| 로그인해도 헤더가 로그인 전 상태로 남는다 (`queryClient.clear()`) | TanStack Query만 따로 돌린 스크립트에서 이전 값이 남음 | 자동 테스트 없음. 스크립트로 `resetQueries()`가 새 값을 읽는 것만 확인 |
