import { useQuery } from "@tanstack/react-query";
import { apiGet, ApiError } from "@/shared/api/client";

export type User = { id: number; email: string | null; nickname: string; role: "USER" | "ADMIN" };

export const meKey = ["me"];

/** 로그인하지 않았으면 data가 null이다. */
export function useMe() {
	return useQuery({
		queryKey: meKey,
		queryFn: async () => {
			try {
				return await apiGet<User>("/api/v1/users/me");
			} catch (error) {
				if (error instanceof ApiError && error.code === "LOGIN_REQUIRED") {
					return null;
				}
				throw error;
			}
		},
	});
}
