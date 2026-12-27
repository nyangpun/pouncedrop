"use client";

import Link from "next/link";
import { useState } from "react";
import { ORDER_STATUS_LABEL, useOrders } from "@/entities/order";
import { formatDateTime, formatPrice } from "@/shared/lib/format";
import { Notice } from "@/shared/ui";
import Pagination from "@/shared/ui/Pagination";
import QueryError from "@/shared/ui/QueryError";

export default function OrderListView() {
	const [page, setPage] = useState(0);
	const orders = useOrders(page);

	if (orders.isPending) {
		return <Notice>불러오는 중</Notice>;
	}
	if (!orders.data) {
		return <QueryError error={orders.error} onRetry={orders.refetch} />;
	}
	return (
		<div className="flex flex-col gap-6">
			<h1 className="text-2xl font-bold">내 주문</h1>
			{orders.data.items.length === 0 && <Notice>주문 내역이 없습니다.</Notice>}
			<ul className="flex flex-col gap-3">
				{orders.data.items.map((order) => (
					<li key={order.id}>
						<Link className="flex justify-between gap-4 rounded border p-4" href={`/orders/${order.id}`}>
							<span>
								{order.productName} {order.quantity}개
								<span className="block text-sm text-gray-600">{formatDateTime(order.createdAt)}</span>
							</span>
							<span className="text-right">
								{ORDER_STATUS_LABEL[order.status]}
								<span className="block">{formatPrice(order.totalAmount)}</span>
							</span>
						</Link>
					</li>
				))}
			</ul>
			<Pagination page={page} totalPages={orders.data.totalPages} onChange={setPage} />
		</div>
	);
}
