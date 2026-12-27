"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { isUnsettled, type Order, orderKeys, type Payment, usePayments } from "@/entities/order";
import { apiSend } from "@/shared/api/client";
import { formatDuration, formatPrice } from "@/shared/lib/format";
import { useRemainingSeconds } from "@/shared/lib/useRemainingSeconds";
import { Button, ErrorMessage } from "@/shared/ui";

const MOCK_CARDS = [
	{ token: "mock-approve", label: "승인되는 카드" },
	{ token: "mock-decline", label: "거절되는 카드" },
	{ token: "mock-timeout-approved", label: "승인됐지만 응답이 없는 카드" },
	{ token: "mock-timeout-lost", label: "요청이 도착하지 않는 카드" },
];

export default function PaymentForm({ order }: { order: Order }) {
	const queryClient = useQueryClient();
	const payments = usePayments(order.id);
	const seconds = useRemainingSeconds(order.paymentDeadline);
	const [cardToken, setCardToken] = useState(MOCK_CARDS[0].token);
	const [idempotencyKey, setIdempotencyKey] = useState(() => crypto.randomUUID());

	const pay = useMutation({
		mutationFn: () =>
			apiSend<Payment>("POST", `/api/v1/orders/${order.id}/payments`, {
				json: { cardToken },
				headers: { "Idempotency-Key": idempotencyKey },
			}),
		// 응답을 받은 시도는 끝난 것이므로 다음 시도는 새 키를 쓴다. 응답을 못 받았으면 같은 키로 다시 보낸다
		onSuccess: () => setIdempotencyKey(crypto.randomUUID()),
		onSettled: () => queryClient.invalidateQueries({ queryKey: orderKeys.all }),
	});

	const last = payments.data?.at(-1);
	if (last && isUnsettled(last)) {
		return <p aria-live="polite">결제 결과를 확인하고 있습니다. 잠시만 기다려 주세요.</p>;
	}
	if (seconds === 0) {
		return <p>결제 기한이 지났습니다. 곧 주문이 만료됩니다.</p>;
	}
	return (
		<form
			className="flex flex-col gap-3"
			onSubmit={(event) => {
				event.preventDefault();
				pay.mutate();
			}}
		>
			<p>{seconds !== null && `${formatDuration(seconds)} 안에 결제해 주세요.`}</p>
			<label className="flex flex-col gap-1 text-sm">
				모의 카드 (실제 돈은 빠지지 않습니다)
				<select
					className="rounded border border-gray-400 px-3 py-2 text-base"
					value={cardToken}
					onChange={(event) => setCardToken(event.target.value)}
				>
					{MOCK_CARDS.map((card) => (
						<option key={card.token} value={card.token}>
							{card.label}
						</option>
					))}
				</select>
			</label>
			{last?.status === "FAILED" && (
				<p role="alert" className="text-red-700">
					결제하지 못했습니다. {last.failureReason}
				</p>
			)}
			<ErrorMessage error={pay.error ?? payments.error} />
			<Button type="submit" disabled={pay.isPending || payments.isPending}>
				{pay.isPending ? "결제하는 중" : `${formatPrice(order.totalAmount)} 결제하기`}
			</Button>
		</form>
	);
}
