"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import type { Product } from "@/entities/product";
import { type QueueStatus, queueKey, useQueueStatus } from "@/entities/queue";
import { useMe } from "@/entities/user";
import OrderForm from "@/features/order/OrderForm";
import { apiSend } from "@/shared/api/client";
import { formatDuration } from "@/shared/lib/format";
import { useRemainingSeconds } from "@/shared/lib/useRemainingSeconds";
import { Button, ErrorMessage } from "@/shared/ui";

function EntryTimer({ expiresAt }: { expiresAt: string }) {
	const seconds = useRemainingSeconds(expiresAt);
	return <p>입장했습니다. {seconds !== null && `${formatDuration(seconds)} 안에 주문해 주세요.`}</p>;
}

export default function QueuePanel({ product }: { product: Product }) {
	const me = useMe();
	const queryClient = useQueryClient();
	const status = useQueueStatus(product.id, Boolean(me.data));
	const url = `/api/v1/products/${product.id}/queue`;
	const enter = useMutation({
		mutationFn: () => apiSend<QueueStatus>("POST", url),
		onSuccess: (data) => queryClient.setQueryData(queueKey(product.id), data),
	});
	const leave = useMutation({
		mutationFn: () => apiSend<void>("DELETE", url),
		onSuccess: () => queryClient.setQueryData<QueueStatus>(queueKey(product.id), { state: "NONE" }),
	});

	if (me.data === null) {
		return (
			<Link className="rounded bg-black px-4 py-2 text-center text-white" href="/login">
				로그인하고 줄 서기
			</Link>
		);
	}

	const queue = status.data;
	return (
		<section aria-live="polite" className="flex flex-col gap-3">
			{queue?.state === "WAITING" && (
				<>
					<p>
						내 순번 <strong className="text-2xl">{queue.position}</strong>번 (전체 {queue.waitingCount}명 대기 중)
					</p>
					<p className="text-sm text-gray-600">창을 닫으면 순번이 사라집니다.</p>
					<Button className="bg-gray-600" disabled={leave.isPending} onClick={() => leave.mutate()}>
						대기 그만두기
					</Button>
				</>
			)}
			{queue?.state === "ENTERED" && (
				<>
					<EntryTimer expiresAt={queue.expiresAt} />
					<OrderForm product={product} queueToken={queue.token} />
				</>
			)}
			{queue?.state === "NONE" && (
				<Button disabled={enter.isPending || product.remainingQuantity === 0} onClick={() => enter.mutate()}>
					{product.remainingQuantity === 0 ? "품절" : "줄 서기"}
				</Button>
			)}
			<ErrorMessage error={enter.error ?? leave.error ?? status.error} />
		</section>
	);
}
