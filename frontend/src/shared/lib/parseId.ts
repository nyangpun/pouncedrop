import { notFound } from "next/navigation";

/** 주소의 번호가 올바르지 않으면 서버에 묻지 않고 404 화면을 보여 준다. */
export function parseId(value: string) {
	const id = Number(value);
	if (!Number.isSafeInteger(id) || id <= 0) {
		notFound();
	}
	return id;
}
