import { useQuery } from "@tanstack/react-query";
import { apiGet, type Page } from "@/shared/api/client";

export type Product = {
	id: number;
	name: string;
	description: string;
	price: number;
	maxPerOrder: number;
	maxPerUser: number;
	openAt: string;
	totalQuantity: number;
	remainingQuantity: number;
};

export const productKeys = {
	all: ["products"],
	detail: (id: number) => ["products", id],
};

export function useProducts(page: number) {
	return useQuery({
		queryKey: [...productKeys.all, "list", page],
		queryFn: () => apiGet<Page<Product>>(`/api/v1/products?page=${page}&size=12`),
	});
}

export function useProduct(id: number) {
	return useQuery({
		queryKey: productKeys.detail(id),
		queryFn: () => apiGet<Product>(`/api/v1/products/${id}`),
		refetchInterval: 5000,
	});
}
