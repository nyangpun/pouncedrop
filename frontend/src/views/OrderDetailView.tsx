"use client";

import { ORDER_STATUS_LABEL, useOrder } from "@/entities/order";
import OrderActions from "@/features/order/OrderActions";
import PaymentForm from "@/features/payment/PaymentForm";
import { formatDateTime, formatPrice } from "@/shared/lib/format";
import { Notice } from "@/shared/ui";
import QueryError from "@/shared/ui/QueryError";

export default function OrderDetailView({ orderId }: { orderId: number }) {
	const detail = useOrder(orderId);

	if (detail.isPending) {
		return <Notice>불러오는 중</Notice>;
	}
	if (!detail.data) {
		return <QueryError error={detail.error} onRetry={detail.refetch} />;
	}
	const { order, histories } = detail.data;
	return (
		<article className="flex flex-col gap-4">
			<h1 className="text-2xl font-bold">주문 {order.id}번</h1>
			<p>
				{order.productName} {order.quantity}개 · {formatPrice(order.totalAmount)}
			</p>
			<p className="text-xl">{ORDER_STATUS_LABEL[order.status]}</p>
			{order.status === "PENDING_PAYMENT" && <PaymentForm order={order} />}
			<OrderActions order={order} />
			<h2 className="font-bold">진행 내역</h2>
			<ol className="flex flex-col gap-1 text-sm">
				{histories.map((history) => (
					<li key={history.to}>
						{formatDateTime(history.changedAt)} · {ORDER_STATUS_LABEL[history.to]} ({history.reason})
					</li>
				))}
			</ol>
		</article>
	);
}
