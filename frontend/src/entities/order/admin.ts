import { useQuery } from "@tanstack/react-query";
import type { Product } from "@/entities/product";
import { apiGet, type Page } from "@/shared/api/client";
import { type Order, orderKeys, type OrderStatus } from "./index";

export type AdminOrder = { order: Order; userId: number; nickname: string };

export type Sales = {
	product: Product;
	statuses: { status: OrderStatus; orders: number; quantity: number }[];
};

export type AdminOrderFilter = { productId?: number; status?: OrderStatus; page: number };

export function useAdminOrders({ productId, status, page }: AdminOrderFilter) {
	const params = new URLSearchParams({ page: String(page), size: "20" });
	if (productId) {
		params.set("productId", String(productId));
	}
	if (status) {
		params.set("status", status);
	}
	return useQuery({
		queryKey: [...orderKeys.all, "admin", params.toString()],
		queryFn: () => apiGet<Page<AdminOrder>>(`/api/v1/admin/orders?${params}`),
	});
}

export function useSales(productId: number) {
	return useQuery({
		queryKey: [...orderKeys.all, "sales", productId],
		queryFn: () => apiGet<Sales>(`/api/v1/admin/orders/sales?productId=${productId}`),
		refetchInterval: 5000,
	});
}
