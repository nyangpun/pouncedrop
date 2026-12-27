"use client";

import Link from "next/link";
import { useState } from "react";
import { useProducts } from "@/entities/product";
import { formatDateTime, formatPrice } from "@/shared/lib/format";
import { Notice } from "@/shared/ui";
import Pagination from "@/shared/ui/Pagination";
import QueryError from "@/shared/ui/QueryError";

export default function ProductListView() {
	const [page, setPage] = useState(0);
	const products = useProducts(page);

	if (products.isPending) {
		return <Notice>불러오는 중</Notice>;
	}
	if (!products.data) {
		return <QueryError error={products.error} onRetry={products.refetch} />;
	}
	return (
		<div className="flex flex-col gap-6">
			<h1 className="text-2xl font-bold">한정판 선주문</h1>
			{products.data.items.length === 0 && <Notice>등록된 상품이 없습니다.</Notice>}
			<ul className="grid gap-4 sm:grid-cols-2">
				{products.data.items.map((product) => (
					<li key={product.id}>
						<Link className="flex flex-col gap-1 rounded border p-4" href={`/products/${product.id}`}>
							<strong>{product.name}</strong>
							<span>{formatPrice(product.price)}</span>
							<span className="text-sm text-gray-600">{formatDateTime(product.openAt)} 오픈</span>
							<span className="text-sm">
								{product.remainingQuantity === 0 ? (
									<strong className="text-red-700">품절</strong>
								) : (
									`${product.remainingQuantity}개 남음`
								)}
							</span>
						</Link>
					</li>
				))}
			</ul>
			<Pagination page={page} totalPages={products.data.totalPages} onChange={setPage} />
		</div>
	);
}
