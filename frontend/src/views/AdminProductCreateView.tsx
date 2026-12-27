"use client";

import { useRouter } from "next/navigation";
import ProductForm from "@/features/admin/ProductForm";

export default function AdminProductCreateView() {
	const router = useRouter();
	return (
		<div className="flex flex-col gap-4">
			<h1 className="text-2xl font-bold">상품 등록</h1>
			<ProductForm onSaved={(product) => router.push(`/admin/products/${product.id}`)} />
		</div>
	);
}
