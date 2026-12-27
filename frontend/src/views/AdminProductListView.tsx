"use client";

import Link from "next/link";
import { useState } from "react";
import { useProducts } from "@/entities/product";
import { formatDateTime } from "@/shared/lib/format";
import { Notice } from "@/shared/ui";
import Pagination from "@/shared/ui/Pagination";
import QueryError from "@/shared/ui/QueryError";

export default function AdminProductListView() {
	const [page, setPage] = useState(0);
	const products = useProducts(page);

	if (products.isPending) {
		return <Notice>불러오는 중</Notice>;
	}
	if (!products.data) {
		return <QueryError error={products.error} onRetry={products.refetch} />;
	}
	return (
		<div className="flex flex-col gap-4">
			<div className="flex items-center justify-between">
				<h1 className="text-2xl font-bold">상품 관리</h1>
				<Link className="rounded bg-black px-4 py-2 text-white" href="/admin/products/new">
					상품 등록
				</Link>
			</div>
			{products.data.items.length === 0 && <Notice>등록된 상품이 없습니다.</Notice>}
			<ul className="flex flex-col gap-3">
				{products.data.items.map((product) => (
					<li key={product.id}>
						<Link className="flex justify-between gap-4 rounded border p-4" href={`/admin/products/${product.id}`}>
							<span>
								{product.name}
								<span className="block text-sm text-gray-600">{formatDateTime(product.openAt)} 오픈</span>
							</span>
							<span>
								{product.remainingQuantity} / {product.totalQuantity}개 남음
							</span>
						</Link>
					</li>
				))}
			</ul>
			<Pagination page={page} totalPages={products.data.totalPages} onChange={setPage} />
		</div>
	);
}
