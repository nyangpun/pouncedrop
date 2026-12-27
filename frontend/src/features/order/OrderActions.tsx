"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { type Order, orderKeys } from "@/entities/order";
import { apiSend } from "@/shared/api/client";
import { Button, ErrorMessage } from "@/shared/ui";

type Refund = { status: "REQUESTED" | "COMPLETED" | "FAILED"; failureReason: string | null };

export default function OrderActions({ order }: { order: Order }) {
	const queryClient = useQueryClient();
	const onSettled = () => queryClient.invalidateQueries({ queryKey: orderKeys.all });
	const cancel = useMutation({
		mutationFn: () => apiSend<void>("POST", `/api/v1/orders/${order.id}/cancel`),
		onSettled,
	});
	const refund = useMutation({
		mutationFn: () => apiSend<Refund>("POST", `/api/v1/orders/${order.id}/refund`),
		onSettled,
	});

	if (order.status === "PENDING_PAYMENT") {
		return (
			<div className="flex flex-col gap-2">
				<ErrorMessage error={cancel.error} />
				<Button className="bg-gray-600" disabled={cancel.isPending} onClick={() => cancel.mutate()}>
					주문 취소
				</Button>
			</div>
		);
	}
	if (order.status === "PAID") {
		return (
			<div className="flex flex-col gap-2">
				<ErrorMessage error={refund.error} />
				{refund.data?.status === "REQUESTED" && <p>환불을 처리하고 있습니다. 잠시 후 다시 확인해 주세요.</p>}
				{refund.data?.status === "FAILED" && (
					<p role="alert" className="text-red-700">
						환불하지 못했습니다. {refund.data.failureReason}
					</p>
				)}
				<Button className="bg-gray-600" disabled={refund.isPending} onClick={() => refund.mutate()}>
					환불 받기
				</Button>
			</div>
		);
	}
	return null;
}
