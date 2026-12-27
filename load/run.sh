#!/usr/bin/env bash
# 사용법: load/run.sh <회원 수> <재고> <대기열 정원>    예: load/run.sh 1000 300 100
set -euo pipefail
cd "$(dirname "$0")"
export USERS="${1:-1000}" STOCK="${2:-300}" CAPACITY="${3:-100}"
compose() { docker compose --profile k6 "$@"; }
sql() { compose exec -T db psql -U load -d load -q -tA -v ON_ERROR_STOP=1 "$@"; }
trap 'docker compose --profile k6 down -v >/dev/null 2>&1' EXIT

compose up -d db redis app >/dev/null 2>&1
# 앱이 테이블을 만들고 요청을 받을 때까지 기다린다
for _ in $(seq 60); do
	if compose logs app 2>/dev/null | grep -q 'Started BackendApplication'; then ready=1; break; fi
	sleep 1
done
[ "${ready:-}" ] || { compose logs --tail 50 app; exit 1; }

export OPEN_AT=$(($(date +%s) + 20))
sql <<SQL
create extension pgcrypto;
insert into users (created_at, updated_at, provider, provider_id, email, password, nickname, role)
select now(), now(), 'LOCAL', 'load' || g || '@example.com', 'load' || g || '@example.com', p.hash, '부하' || g, 'USER'
from generate_series(1, $USERS) g, (select crypt('load-test-password', gen_salt('bf', 10)) as hash) p;
insert into product (created_at, updated_at, name, description, price, max_per_order, max_per_user, open_at)
values (now(), now(), '부하 테스트 상품', '', 1000, 1, 1, to_timestamp($OPEN_AT));
insert into stock (product_id, total_quantity, quantity, version) values (1, $STOCK, $STOCK, 0);
SQL

echo "== users=$USERS stock=$STOCK capacity=$CAPACITY"
compose run --rm -T k6 2>&1 | grep -vE '^ *(Container|Network|time=.*level=warning)' || true
echo "orders: $(sql -c "select string_agg(status || '=' || n, ' ') from (select status, count(*) n from orders group by status) s") remaining: $(sql -c 'select quantity from stock')"
echo "app errors: $(compose logs app 2>/dev/null | grep -c ' ERROR ' || true)"
