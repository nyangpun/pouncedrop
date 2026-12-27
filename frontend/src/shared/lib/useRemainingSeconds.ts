import { useSyncExternalStore } from "react";

function subscribe(onChange: () => void) {
	const timer = setInterval(onChange, 1000);
	return () => clearInterval(timer);
}

/** 목표 시각까지 남은 초. 서버에서 그릴 때는 현재 시각을 알 수 없어 null이다. */
export function useRemainingSeconds(iso: string): number | null {
	const now = useSyncExternalStore(
		subscribe,
		() => Math.floor(Date.now() / 1000),
		() => null,
	);
	return now === null ? null : Math.max(0, Math.ceil(new Date(iso).getTime() / 1000) - now);
}
