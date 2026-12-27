// 한 명이 한 번씩: 로그인 → 오픈 시각까지 대기 → 줄 서기 → 순번 확인(2초마다) → 주문 → 결제
import http from 'k6/http';
import { sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';

const BASE = 'http://app:8080/api/v1';
const PRODUCT_ID = 1;
const openAt = Number(__ENV.OPEN_AT) * 1000;
const users = Number(__ENV.USERS);

export const options = {
	scenarios: { sale: { executor: 'per-vu-iterations', vus: users, iterations: 1, maxDuration: '3m' } },
	summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max', 'count'],
	// 품절과 재시도 소진(409)은 정상 응답이다
	thresholds: { unexpected: ['count==0'] },
};
http.setResponseCallback(http.expectedStatuses({ min: 200, max: 299 }, 409));

const waited = new Trend('time_to_entry', true);
const finished = new Trend('time_to_paid', true);
const paid = new Counter('result_paid');
const soldOut = new Counter('result_sold_out');
const conflict = new Counter('result_conflict');
const unexpected = new Counter('unexpected');

function fail(step, response) {
	unexpected.add(1, { step });
	console.error(`${step} ${response.status} ${response.body}`);
}

function send(name, path, body, headers = {}) {
	const csrf = http.get(`${BASE}/auth/csrf`, { tags: { name: 'csrf' } }).json('data');
	return http.post(`${BASE}${path}`, body, {
		headers: { ...headers, [csrf.headerName]: csrf.token }, tags: { name }, timeout: '60s',
	});
}

export default function () {
	const json = { 'Content-Type': 'application/json' };
	sleep(Math.random() * 10);
	const login = send('login', '/auth/login', { email: `load${__VU}@example.com`, password: 'load-test-password' });
	if (login.status !== 200) {
		return fail('login', login);
	}
	sleep(Math.max(0, (openAt - Date.now()) / 1000));

	const startedAt = Date.now();
	let queue = send('queue_enter', `/products/${PRODUCT_ID}/queue`, null);
	while (queue.status === 200 && queue.json('data.state') === 'WAITING') {
		sleep(2);
		queue = http.get(`${BASE}/products/${PRODUCT_ID}/queue`, { tags: { name: 'queue_status' } });
	}
	if (queue.status !== 200 || queue.json('data.state') !== 'ENTERED') {
		return fail('queue', queue);
	}
	waited.add(Date.now() - startedAt);

	const order = send('order', '/orders', JSON.stringify({ productId: PRODUCT_ID, quantity: 1 }),
		{ ...json, 'Idempotency-Key': `load-order-${__VU}`, 'X-Queue-Token': queue.json('data.token') });
	if (order.status === 409) {
		(order.json('code') === 'OUT_OF_STOCK' ? soldOut : conflict).add(1);
		return;
	}
	if (order.status !== 201) {
		return fail('order', order);
	}
	const payment = send('payment', `/orders/${order.json('data.id')}/payments`,
		JSON.stringify({ cardToken: 'mock-approve' }), { ...json, 'Idempotency-Key': `load-payment-${__VU}` });
	if (payment.status !== 200 || payment.json('data.status') !== 'APPROVED') {
		return fail('payment', payment);
	}
	paid.add(1);
	finished.add(Date.now() - startedAt);
}

export function handleSummary(data) {
	const m = data.metrics;
	const count = (name) => (m[name] ? m[name].values.count : 0);
	const lines = [`paid=${count('result_paid')} sold_out=${count('result_sold_out')} conflict=${count('result_conflict')} unexpected=${count('unexpected')} requests=${count('http_reqs')}`];
	for (const name of Object.keys(m).sort()) {
		if (name.startsWith('http_req_duration{') || name.startsWith('time_to_')) {
			const v = m[name].values;
			lines.push(`${name} med=${v.med.toFixed(0)}ms p95=${v['p(95)'].toFixed(0)}ms p99=${v['p(99)'].toFixed(0)}ms max=${v.max.toFixed(0)}ms n=${v.count}`);
		}
	}
	return { stdout: lines.join('\n') + '\n' };
}

// 요청별 시간을 요약에 나오게 하려면 조건 없는 threshold가 필요하다
for (const name of ['login', 'queue_enter', 'queue_status', 'order', 'payment']) {
	options.thresholds[`http_req_duration{name:${name}}`] = ['max>=0'];
}
