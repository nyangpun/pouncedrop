import Link from "next/link";
import { ApiError } from "@/shared/api/client";
import { Button } from "./index";

/** 화면 전체를 대신하는 오류. 로그인이 필요하면 로그인으로, 아니면 다시 시도로 이어 준다. */
export default function QueryError({ error, onRetry }: { error: Error; onRetry: () => void }) {
	const needsLogin = error instanceof ApiError && error.code === "LOGIN_REQUIRED";
	return (
		<div role="alert" className="flex flex-col items-center gap-4 py-10">
			<p>{error.message}</p>
			{needsLogin ? (
				<Link className="rounded bg-black px-4 py-2 text-white" href="/login">
					로그인하기
				</Link>
			) : (
				<Button onClick={onRetry}>다시 시도</Button>
			)}
		</div>
	);
}
