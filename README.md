# PounceDrop

게임 굿즈 한정판을 정해진 시각에 선착순으로 파는 사이트입니다. 한꺼번에 몰리는 주문을 재고보다 많이 팔지 않고, 돈을 두 번 받지 않고 처리하는 것을 목표로 만든 백엔드 포트폴리오입니다.

## 핵심
- **초과 판매 방지**: 낙관적 락과 재시도로 재고를 줄입니다. 락이 없을 때 재고 100개에 주문 500건이 들어가는 것을 먼저 재현하고, 네 가지 방식을 비교했습니다.
- **대기열**: Redis와 Lua로 상품별 입장 인원을 제한합니다.
- **결제**: 멱등키로 중복 결제를 막고, 응답을 못 받은 결제는 PG에 조회해서 확정합니다.
- **1인당 구매 제한**: 같은 회원이 동시에 여러 번 주문해도 상품별 한도를 넘지 않습니다. 취소, 만료, 환불되면 다시 살 수 있습니다.
- **결제 기한 만료**: 결제하지 않은 주문을 만료시키고 재고를 돌려놓습니다. 결제와 만료가 겹쳐도 하나만 성공합니다.

## 기술
| 영역 | 사용 |
|---|---|
| 백엔드 | Java 21, Spring Boot 3.5, Spring Security, JPA, QueryDSL |
| 저장소 | PostgreSQL 16, Redis 7.4 |
| 테스트 | JUnit 5, Testcontainers |
| 프론트 | Next.js 16, React 19, TanStack Query, Tailwind CSS |

## 구조
```mermaid
flowchart LR
	F[Next.js] -->|세션 쿠키| A[Spring Boot]
	A -->|대기열, 입장 토큰| R[(Redis)]
	A -->|회원, 상품, 재고, 주문, 결제| P[(PostgreSQL)]
	A -->|승인, 조회, 환불| G[모의 PG]
	S[스케줄러] -.->|1초: 입장| R
	S -.->|10초: 주문 만료, 결제 확정| P
```

### 주문 흐름
```mermaid
sequenceDiagram
	participant U as 사용자
	participant A as 서버
	participant R as Redis
	participant D as PostgreSQL
	participant G as PG
	U->>A: 줄 서기
	A->>R: 대기열에 추가
	loop 2초마다
		U->>A: 순번 확인
	end
	R-->>U: 입장 토큰
	U->>A: 주문 (멱등키, 입장 토큰)
	A->>D: 주문 저장 + 재고 차감 (충돌하면 재시도)
	A->>R: 자리 비움
	U->>A: 결제 (멱등키)
	A->>D: 결제 시작 기록
	A->>G: 승인 요청 (트랜잭션 밖)
	A->>D: 결과 반영, 주문 PAID
```

### ERD
```mermaid
erDiagram
	USERS ||--o{ ORDERS : places
	PRODUCT ||--|| STOCK : has
	PRODUCT ||--o{ ORDERS : ordered
	ORDERS ||--|{ ORDER_STATUS_HISTORY : records
	ORDERS ||--o{ PAYMENT : tries
	PAYMENT ||--o| REFUND : refunds

	USERS {
		bigint id PK
		varchar provider UK "provider + provider_id"
		varchar provider_id UK
		varchar email
		varchar password "OAuth 회원은 없음"
		varchar nickname
		varchar role
	}
	PRODUCT {
		bigint id PK
		varchar name
		varchar description
		bigint price
		int max_per_order "한 주문"
		int max_per_user "한 회원의 합"
		timestamptz open_at
	}
	STOCK {
		bigint id PK
		bigint product_id FK,UK
		int total_quantity
		int quantity "남은 수량"
		bigint version "낙관적 락"
	}
	ORDERS {
		bigint id PK
		bigint user_id FK,UK "user_id + idempotency_key"
		varchar idempotency_key UK
		bigint product_id FK
		int quantity
		bigint unit_price
		bigint total_amount
		varchar status
		timestamptz payment_deadline
	}
	ORDER_STATUS_HISTORY {
		bigint id PK
		bigint order_id FK
		varchar from_status
		varchar to_status
		varchar reason
		timestamptz changed_at
	}
	PAYMENT {
		bigint id PK
		bigint order_id FK
		bigint amount
		varchar idempotency_key UK
		varchar status
		varchar pg_transaction_id
		varchar failure_reason
	}
	REFUND {
		bigint id PK
		bigint payment_id FK,UK
		bigint amount
		varchar status
		int attempt "거절 후 재요청 횟수"
		varchar pg_refund_id
		varchar failure_reason
	}
```
대기열은 Redis에만 있고 테이블이 없습니다.

### 주문 상태
```mermaid
stateDiagram-v2
	[*] --> PENDING_PAYMENT
	PENDING_PAYMENT --> PAID: 결제 승인
	PENDING_PAYMENT --> CANCELLED: 사용자 취소
	PENDING_PAYMENT --> EXPIRED: 결제 기한 초과
	PAID --> SHIPPING: 배송 시작
	PAID --> CANCELLED: 환불
	SHIPPING --> COMPLETED: 배송 완료
```

## 실행 방법
Java 21, Docker, Node 20, pnpm이 필요합니다.

1. 루트의 `.env.default`를 `.env`로 복사하고 `POSTGRES_PASSWORD`를 정합니다.
2. PostgreSQL(15432)과 Redis(16379)를 띄웁니다.
   ```bash
   docker compose up -d
   ```
3. 백엔드를 실행합니다. 같은 `POSTGRES_PASSWORD`를 환경변수로 줍니다. 관리자 화면(`/admin`)을 쓰려면 `ADMIN_EMAIL`, `ADMIN_PASSWORD`도 줍니다. dev 프로필에서만 관리자 계정을 만듭니다.
   ```bash
   cd backend
   ./gradlew bootRun
   ```
4. 프론트를 실행합니다. `.env.default`를 `.env.local`로 복사합니다.
   ```bash
   cd frontend
   pnpm install
   pnpm dev
   ```
5. http://localhost:3000 에 접속합니다. API 문서는 http://localhost:8080/swagger-ui.html 에 있습니다.

구글, 카카오 로그인을 쓰려면 `backend/src/main/resources/application-secret.yml.default`를 `application-secret.yml`로 복사해 키를 넣습니다. 키가 없어도 이메일 로그인과 나머지 기능은 동작합니다.

### 테스트
Docker만 켜져 있으면 됩니다. PostgreSQL과 Redis는 Testcontainers가 띄웁니다. 가입부터 환불까지의 HTTP 흐름, 권한과 CSRF, Redis 컨테이너를 멈춘 상황, 결제 타임아웃까지 확인합니다.
```bash
cd backend
./gradlew clean build
```

## 동시성 실험 결과
요청 500건을 스레드 32개로 동시에 보냈습니다. 시간은 5회 중앙값이고, 자세한 조건은 [docs/concurrency.md](docs/concurrency.md)에 있습니다.

| 방식 | 재고 100개일 때 판매 | 시간 | 재고 500개일 때 판매 | 시간 |
|---|---|---|---|---|
| 락 없음 | **500 (초과 판매)** | 406ms | - | - |
| 낙관적 락 + 재시도 (선택) | 100 | 421ms | 496 | 1567ms |
| 비관적 락 | 100 | 523ms | 500 | 1064ms |
| 조건부 UPDATE | 100 | 192ms | 500 | 404ms |
| Redis Lua | 100 | 43ms | 500 | 135ms |

낙관적 락은 모두가 계속 부딪히는 상황에서 가장 느렸습니다. 대기열로 동시 주문을 줄이는 구조라 선택했고, 충돌이 많아지면 조건부 UPDATE로 바꾸는 것이 다음 선택입니다.

## 관리자 화면
관리자로 로그인하면 `/admin`에서 상품 등록과 수정, 재고와 오픈 시각 설정, 판매 현황(남은 재고, 상태별 주문 수), 전체 주문 조회와 배송 처리를 할 수 있습니다. 일반 회원은 화면과 API 모두 막힙니다.

## 부하 테스트 결과
회원 1,000명이 동시에 줄을 서서 재고 1,000개를 모두 결제했고, 초과 판매와 서버 오류는 없었습니다. 대기열이 없을 때와의 비교와 조건은 [docs/performance.md](docs/performance.md)에 있습니다.

## 한계
- 1인당 구매 제한은 계정 기준입니다. 한 사람이 계정을 여러 개 만들면 막지 못합니다.
- 로그인 시도 횟수 제한이 없습니다.
- 로그인 세션이 서버 메모리에 있습니다. 서버를 여러 대로 늘리려면 Spring Session Redis가 필요합니다.
- 재시도를 다 쓴 주문은 재고가 남아 있어도 실패하고, 사용자가 다시 눌러야 합니다.
- PG는 모의 구현입니다. 처리 결과를 메모리에 두어 서버를 다시 켜면 사라집니다.
- 스키마를 `ddl-auto`로 관리합니다. 운영하려면 마이그레이션 도구가 필요합니다.
- 부분 환불과 배송 후 반품은 없습니다.

## 향후 과제
- 같은 앱 키를 쓰는 Purrview와의 통합 로그인(SSO). 지금은 두 서비스의 회원과 DB가 분리되어 있습니다.

## 문서
- [결정 기록](docs/decisions.md)
- [동시성 실험](docs/concurrency.md)
- [성능 점검](docs/performance.md)
- [원복 검증](docs/verification.md)
- [예상 질문과 답](docs/interview.md)
- [진행 상황](docs/PROGRESS.md)
