"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMe } from "@/entities/user";
import { apiSend } from "@/shared/api/client";

export default function Header() {
	const router = useRouter();
	const queryClient = useQueryClient();
	const me = useMe();
	const logout = useMutation({
		mutationFn: () => apiSend<void>("POST", "/api/v1/auth/logout"),
		onSuccess: () => {
			// clear는 화면에 떠 있는 로그인 정보를 다시 읽지 않는다
			queryClient.resetQueries();
			router.push("/");
		},
	});

	return (
		<header className="border-b">
			<nav className="mx-auto flex h-16 max-w-4xl items-center gap-4 px-4">
				<Link className="font-bold" href="/">
					PounceDrop
				</Link>
				<span className="flex-1" />
				{me.data && (
					<>
						{me.data.role === "ADMIN" && <Link href="/admin">관리</Link>}
						<Link href="/orders">내 주문</Link>
						<span className="text-gray-600">{me.data.nickname}</span>
						<button type="button" disabled={logout.isPending} onClick={() => logout.mutate()}>
							로그아웃
						</button>
					</>
				)}
				{me.data === null && <Link href="/login">로그인</Link>}
			</nav>
		</header>
	);
}
