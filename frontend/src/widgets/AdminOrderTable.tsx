"use client";

import { useState } from "react";
import { ORDER_STATUS_LABEL, type OrderStatus } from "@/entities/order";
import { useAdminOrders } from "@/entities/order/admin";
import DeliveryButton from "@/features/admin/DeliveryButton";
import { formatDateTime, formatPrice } from "@/shared/lib/format";
import { Notice } from "@/shared/ui";
import Pagination from "@/shared/ui/Pagination";
import QueryError from "@/shared/ui/QueryError";

/** productId를 주면 그 상품의 주문만 보여 준다. */
export default function AdminOrderTable({ productId }: { productId?: number }) {
	const [filter, setFilter] = useState<{ status?: OrderStatus; page: number }>({ page: 0 });
	const orders = useAdminOrders({ productId, ...filter });

	return (
		<div className="flex flex-col gap-4">
			<label className="flex items-center gap-2">
				상태
				<select
					className="rounded border border-gray-400 px-2 py-1"
					value={filter.status ?? ""}
					onChange={(event) =>
						setFilter({ status: (event.target.value || undefined) as OrderStatus | undefined, page: 0 })
					}
				>
					<option value="">전체</option>
					{Object.entries(ORDER_STATUS_LABEL).map(([status, label]) => (
						<option key={status} value={status}>
							{label}
						</option>
					))}
				</select>
			</label>
			{orders.isPending && <Notice>불러오는 중</Notice>}
			{!orders.isPending && !orders.data && <QueryError error={orders.error} onRetry={orders.refetch} />}
			{orders.data?.items.length === 0 && <Notice>주문이 없습니다.</Notice>}
			{orders.data && orders.data.items.length > 0 && (
				<div className="overflow-x-auto">
					<table className="w-full text-left text-sm">
						<thead>
							<tr className="border-b">
								<th className="p-2">번호</th>
								<th className="p-2">회원</th>
								<th className="p-2">상품</th>
								<th className="p-2">금액</th>
								<th className="p-2">주문 시각</th>
								<th className="p-2">상태</th>
								<th className="p-2">배송</th>
							</tr>
						</thead>
						<tbody>
							{orders.data.items.map(({ order, userId, nickname }) => (
								<tr key={order.id} className="border-b">
									<td className="p-2">{order.id}</td>
									<td className="p-2">
										{nickname} ({userId})
									</td>
									<td className="p-2">
										{order.productName} {order.quantity}개
									</td>
									<td className="p-2">{formatPrice(order.totalAmount)}</td>
									<td className="p-2">{formatDateTime(order.createdAt)}</td>
									<td className="p-2">{ORDER_STATUS_LABEL[order.status]}</td>
									<td className="p-2">
										<DeliveryButton order={order} />
									</td>
								</tr>
							))}
						</tbody>
					</table>
				</div>
			)}
			{orders.data && (
				<Pagination
					page={filter.page}
					totalPages={orders.data.totalPages}
					onChange={(page) => setFilter({ ...filter, page })}
				/>
			)}
		</div>
	);
}
