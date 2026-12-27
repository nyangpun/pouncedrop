# 결정 기록

## 세팅
- **H2를 빼고 PostgreSQL만 쓴다.** 락과 유니크 제약 동작이 DB마다 달라서, 테스트도 Testcontainers로 같은 PostgreSQL을 쓴다.
- **포트는 PostgreSQL 15432, Redis 16379이고 127.0.0.1에만 연다.** 다른 프로젝트와 겹치지 않게 했다.
- **세션 쿠키 이름은 `POUNCESESSION`이다.** 쿠키는 포트를 구분하지 않아서 localhost의 다른 서비스와 `JSESSIONID`가 충돌한다.
- **스키마는 `ddl-auto: update`로 관리한다.** 시작 틀의 방식을 유지했다. 운영하려면 Flyway 같은 마이그레이션 도구가 필요하다.
- **시각은 UTC `Instant`로 저장하고 `Clock`을 주입한다.** 오픈 시각과 결제 기한을 테스트에서 고정하기 위해서다.
