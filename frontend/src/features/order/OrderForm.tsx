"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { type Order, orderKeys } from "@/entities/order";
import { type Product, productKeys } from "@/entities/product";
import { queueKey } from "@/entities/queue";
import { apiSend } from "@/shared/api/client";
import { formatPrice } from "@/shared/lib/format";
import { Button, ErrorMessage } from "@/shared/ui";

export default function OrderForm({ product, queueToken }: { product: Product; queueToken: string }) {
	const router = useRouter();
	const queryClient = useQueryClient();
	const [quantity, setQuantity] = useState(1);
	// 응답을 못 받아 다시 눌러도 주문이 하나만 생기도록 같은 내용이면 같은 키를 쓴다
	const [idempotencyKey, setIdempotencyKey] = useState(() => crypto.randomUUID());

	const order = useMutation({
		mutationFn: () =>
			apiSend<Order>("POST", "/api/v1/orders", {
				json: { productId: product.id, quantity },
				headers: { "Idempotency-Key": idempotencyKey, "X-Queue-Token": queueToken },
			}),
		onSuccess: (created) => router.push(`/orders/${created.id}`),
		onSettled: () => {
			queryClient.invalidateQueries({ queryKey: orderKeys.all });
			queryClient.invalidateQueries({ queryKey: productKeys.detail(product.id) });
			queryClient.invalidateQueries({ queryKey: queueKey(product.id) });
		},
	});

	const max = Math.min(product.maxPerOrder, product.maxPerUser, product.remainingQuantity);

	return (
		<form
			className="flex flex-col gap-3"
			onSubmit={(event) => {
				event.preventDefault();
				order.mutate();
			}}
		>
			<label className="flex items-center gap-2">
				수량
				<select
					className="rounded border border-gray-400 px-2 py-1"
					value={quantity}
					onChange={(event) => {
						setQuantity(Number(event.target.value));
						setIdempotencyKey(crypto.randomUUID());
					}}
				>
					{Array.from({ length: Math.max(max, quantity) }, (_, index) => index + 1).map((value) => (
						<option key={value} value={value}>
							{value}
						</option>
					))}
				</select>
			</label>
			<p>합계 {formatPrice(product.price * quantity)}</p>
			{max < quantity && (
				<p className="text-red-700">{max === 0 ? "품절되었습니다." : `${max}개만 남았습니다. 수량을 줄여 주세요.`}</p>
			)}
			<ErrorMessage error={order.error} />
			<Button type="submit" disabled={order.isPending || order.isSuccess || max < quantity}>
				{order.isPending ? "주문하는 중" : "주문하기"}
			</Button>
		</form>
	);
}
