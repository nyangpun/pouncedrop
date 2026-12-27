import { useQuery } from "@tanstack/react-query";
import { apiGet } from "@/shared/api/client";

export type QueueStatus =
	| { state: "NONE" }
	| { state: "WAITING"; position: number; waitingCount: number }
	| { state: "ENTERED"; token: string; expiresAt: string };

export const queueKey = (productId: number) => ["queue", productId];

/** 순번 조회가 접속 확인을 겸하므로 탭이 숨어 있어도 계속 조회한다. */
export function useQueueStatus(productId: number, enabled: boolean) {
	return useQuery({
		queryKey: queueKey(productId),
		queryFn: () => apiGet<QueueStatus>(`/api/v1/products/${productId}/queue`),
		enabled,
		refetchInterval: (query) => (query.state.data?.state === "NONE" ? false : 2000),
		refetchIntervalInBackground: true,
	});
}
