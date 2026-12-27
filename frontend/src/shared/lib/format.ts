export function formatPrice(price: number) {
	return `${price.toLocaleString("ko-KR")}원`;
}

export function formatDateTime(iso: string) {
	return new Date(iso).toLocaleString("ko-KR", { dateStyle: "medium", timeStyle: "medium", timeZone: "Asia/Seoul" });
}

export function formatDuration(seconds: number) {
	const hours = Math.floor(seconds / 3600);
	const minutes = Math.floor((seconds % 3600) / 60);
	const rest = String(seconds % 60).padStart(2, "0");
	return hours > 0 ? `${hours}:${String(minutes).padStart(2, "0")}:${rest}` : `${minutes}:${rest}`;
}

const KOREA_OFFSET_MILLIS = 9 * 60 * 60 * 1000;

/** datetime-local 입력칸에 넣을 한국 시각. 브라우저의 시간대와 상관없이 화면의 다른 시각과 맞춘다. */
export function toKoreanInput(iso: string) {
	return new Date(new Date(iso).getTime() + KOREA_OFFSET_MILLIS).toISOString().slice(0, 19);
}

export function fromKoreanInput(value: string) {
	return new Date(`${value}+09:00`).toISOString();
}
