"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { type Order, orderKeys } from "@/entities/order";
import { apiSend } from "@/shared/api/client";
import { Button, ErrorMessage } from "@/shared/ui";

/** 결제된 주문은 배송 시작으로, 배송 중인 주문은 배송 완료로 넘긴다. */
export default function DeliveryButton({ order }: { order: Order }) {
	const queryClient = useQueryClient();
	const action = order.status === "PAID" ? "ship" : "complete";
	const deliver = useMutation({
		mutationFn: () => apiSend<void>("POST", `/api/v1/admin/orders/${order.id}/${action}`),
		onSettled: () => queryClient.invalidateQueries({ queryKey: orderKeys.all }),
	});

	if (order.status !== "PAID" && order.status !== "SHIPPING") {
		return null;
	}
	return (
		<>
			<Button disabled={deliver.isPending} onClick={() => deliver.mutate()}>
				{action === "ship" ? "배송 시작" : "배송 완료"}
			</Button>
			<ErrorMessage error={deliver.error} />
		</>
	);
}
