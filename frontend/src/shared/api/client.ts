export const API_BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

type ApiResponse<T> = { code: string; message: string | null; data: T };

export class ApiError extends Error {
	constructor(
		readonly code: string,
		message: string,
	) {
		super(message);
	}
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
	let response: Response;
	try {
		response = await fetch(`${API_BASE_URL}${path}`, { ...init, credentials: "include" });
	} catch {
		throw new ApiError("NETWORK_ERROR", "서버에 연결하지 못했습니다. 잠시 후 다시 시도해 주세요.");
	}
	const body = (await response.json().catch(() => null)) as ApiResponse<T> | null;
	if (!response.ok || !body) {
		throw new ApiError(body?.code ?? "UNKNOWN", body?.message ?? "요청을 처리하지 못했습니다.");
	}
	return body.data;
}

export function apiGet<T>(path: string) {
	return request<T>(path);
}

type SendOptions = { json?: unknown; form?: Record<string, string>; headers?: Record<string, string> };

/** 로그인하면 CSRF 토큰이 바뀌므로 보낼 때마다 새로 받는다. */
export async function apiSend<T>(method: "POST" | "PUT" | "DELETE", path: string, options: SendOptions = {}) {
	const csrf = await apiGet<{ headerName: string; token: string }>("/api/v1/auth/csrf");
	const headers: Record<string, string> = { ...options.headers, [csrf.headerName]: csrf.token };
	let body: BodyInit | undefined;
	if (options.json !== undefined) {
		headers["Content-Type"] = "application/json";
		body = JSON.stringify(options.json);
	} else if (options.form) {
		body = new URLSearchParams(options.form);
	}
	return request<T>(path, { method, headers, body });
}

export type Page<T> = { items: T[]; page: number; size: number; totalItems: number; totalPages: number };
