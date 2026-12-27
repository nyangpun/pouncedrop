import { useQuery } from "@tanstack/react-query";
import { apiGet, type Page } from "@/shared/api/client";

export type OrderStatus = "PENDING_PAYMENT" | "PAID" | "SHIPPING" | "COMPLETED" | "CANCELLED" | "EXPIRED";

export type Order = {
	id: number;
	productId: number;
	productName: string;
	quantity: number;
	unitPrice: number;
	totalAmount: number;
	status: OrderStatus;
	paymentDeadline: string;
	createdAt: string;
};

export type OrderDetail = {
	order: Order;
	histories: { from: OrderStatus | null; to: OrderStatus; reason: string; changedAt: string }[];
};

export type Payment = {
	id: number;
	amount: number;
	status: "IN_PROGRESS" | "UNKNOWN" | "APPROVED" | "FAILED" | "REFUNDED";
	failureReason: string | null;
	createdAt: string;
};

export const ORDER_STATUS_LABEL: Record<OrderStatus, string> = {
	PENDING_PAYMENT: "결제 대기",
	PAID: "결제 완료",
	SHIPPING: "배송 중",
	COMPLETED: "배송 완료",
	CANCELLED: "취소됨",
	EXPIRED: "기한 만료",
};

export const orderKeys = {
	all: ["orders"],
	detail: (id: number) => ["orders", id],
	payments: (id: number) => ["orders", id, "payments"],
};

export function isUnsettled(payment: Payment) {
	return payment.status === "IN_PROGRESS" || payment.status === "UNKNOWN";
}

export function useOrders(page: number) {
	return useQuery({
		queryKey: [...orderKeys.all, "list", page],
		queryFn: () => apiGet<Page<Order>>(`/api/v1/orders?page=${page}&size=10`),
	});
}

export function useOrder(id: number) {
	return useQuery({
		queryKey: orderKeys.detail(id),
		queryFn: () => apiGet<OrderDetail>(`/api/v1/orders/${id}`),
		refetchInterval: (query) => (query.state.data?.order.status === "PENDING_PAYMENT" ? 5000 : false),
	});
}

export function usePayments(orderId: number) {
	return useQuery({
		queryKey: orderKeys.payments(orderId),
		queryFn: () => apiGet<Payment[]>(`/api/v1/orders/${orderId}/payments`),
		refetchInterval: (query) => (query.state.data?.some(isUnsettled) ? 3000 : false),
	});
}
