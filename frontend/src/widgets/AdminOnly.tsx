"use client";

import Link from "next/link";
import type { ReactNode } from "react";
import { useMe } from "@/entities/user";
import { Notice } from "@/shared/ui";
import QueryError from "@/shared/ui/QueryError";

/** 관리자가 아니면 화면을 보여 주지 않는다. 실제 권한은 서버가 모든 요청에서 확인한다. */
export default function AdminOnly({ children }: { children: ReactNode }) {
	const me = useMe();

	if (me.isPending) {
		return <Notice>불러오는 중</Notice>;
	}
	if (me.isError) {
		return <QueryError error={me.error} onRetry={me.refetch} />;
	}
	if (me.data?.role !== "ADMIN") {
		return <Notice>관리자만 볼 수 있습니다.</Notice>;
	}
	return (
		<div className="flex flex-col gap-6">
			<nav className="flex gap-4 border-b pb-2">
				<Link href="/admin">상품 관리</Link>
				<Link href="/admin/orders">전체 주문</Link>
			</nav>
			{children}
		</div>
	);
}
