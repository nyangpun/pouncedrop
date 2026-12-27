# PounceDrop

정해진 오픈 시각에 선착순으로 파는 게임 굿즈 선주문 사이트. 핵심은 동시성, 대기열, 결제 흐름이다.

## 먼저 읽을 것
- `docs/PROGRESS.md`: 단계별 상태. 작업을 재개하면 이 파일부터 읽는다
- `docs/decisions.md`: 정한 것과 이유
- `docs/concurrency.md`: 동시성 실험 결과

## 구조
- `backend/`: Spring Boot 3.5, Java 21, JPA + QueryDSL. `domain/<도메인>/{controller,dto,entity,repository,service}`와 `global/`
- `frontend/`: Next.js (최소 화면)

## 검증
- 백엔드: `backend`에서 `./gradlew clean build` (Docker 필요, Testcontainers 사용)
- 프론트: `frontend`에서 `pnpm build`, `pnpm lint`
- 앱을 직접 실행하지 않는다 (bootRun, pnpm dev)

## 규칙
- 탭 들여쓰기, 생성자 주입, 얇은 컨트롤러. 엔티티를 응답에 직접 노출하지 않는다
- 현재 시각은 `Clock` 빈에서 얻는다
- PG 호출은 DB 트랜잭션 밖에서 한다
- 락 순서는 항상 주문 → 재고
- 비밀 값은 커밋하지 않는다. `.env`, `application-secret.yml`은 예시 파일만 둔다
- 커밋 메시지는 한글. force push, 이력 수정 금지
