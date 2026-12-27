"use client";

import { Button } from "@/shared/ui";

export default function ErrorPage({ reset }: { reset: () => void }) {
	return (
		<div role="alert" className="flex flex-col items-center gap-4 py-10">
			<p>화면을 표시하지 못했습니다.</p>
			<Button onClick={reset}>다시 시도</Button>
		</div>
	);
}
