"use client";

import { ORDER_STATUS_LABEL } from "@/entities/order";
import { useSales } from "@/entities/order/admin";
import ProductForm from "@/features/admin/ProductForm";
import StockForm from "@/features/admin/StockForm";
import { Notice } from "@/shared/ui";
import QueryError from "@/shared/ui/QueryError";
import AdminOrderTable from "@/widgets/AdminOrderTable";

export default function AdminProductDetailView({ productId }: { productId: number }) {
	const sales = useSales(productId);

	if (sales.isPending) {
		return <Notice>불러오는 중</Notice>;
	}
	if (!sales.data) {
		return <QueryError error={sales.error} onRetry={sales.refetch} />;
	}
	const { product, statuses } = sales.data;
	return (
		<div className="flex flex-col gap-8">
			<h1 className="text-2xl font-bold">{product.name}</h1>
			<section className="flex flex-col gap-3">
				<h2 className="text-xl font-bold">판매 현황</h2>
				<p>
					{product.totalQuantity}개 중 <strong>{product.remainingQuantity}개</strong> 남음
				</p>
				<table className="w-full max-w-md text-left">
					<thead>
						<tr className="border-b">
							<th className="p-2">상태</th>
							<th className="p-2">주문</th>
							<th className="p-2">수량</th>
						</tr>
					</thead>
					<tbody>
						{statuses.map(({ status, orders, quantity }) => (
							<tr key={status} className="border-b">
								<td className="p-2">{ORDER_STATUS_LABEL[status]}</td>
								<td className="p-2">{orders}건</td>
								<td className="p-2">{quantity}개</td>
							</tr>
						))}
					</tbody>
				</table>
			</section>
			<section className="flex flex-col gap-3">
				<h2 className="text-xl font-bold">재고</h2>
				<StockForm product={product} />
			</section>
			<section className="flex flex-col gap-3">
				<h2 className="text-xl font-bold">상품 정보</h2>
				<ProductForm product={product} />
			</section>
			<section className="flex flex-col gap-3">
				<h2 className="text-xl font-bold">주문</h2>
				<AdminOrderTable productId={productId} />
			</section>
		</div>
	);
}
