"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { API_BASE_URL, apiSend } from "@/shared/api/client";
import { Button, ErrorMessage, Field } from "@/shared/ui";

export default function LoginForm() {
	const router = useRouter();
	const queryClient = useQueryClient();
	const login = useMutation({
		mutationFn: (form: Record<string, string>) => apiSend<void>("POST", "/api/v1/auth/login", { form }),
		onSuccess: () => {
			// clear는 화면에 떠 있는 로그인 정보를 다시 읽지 않는다
			queryClient.resetQueries();
			router.push("/");
		},
	});

	return (
		<form
			className="flex flex-col gap-4"
			onSubmit={(event) => {
				event.preventDefault();
				const data = new FormData(event.currentTarget);
				login.mutate({ email: String(data.get("email")), password: String(data.get("password")) });
			}}
		>
			<Field label="이메일" name="email" type="email" autoComplete="email" required />
			<Field label="비밀번호" name="password" type="password" autoComplete="current-password" required />
			<ErrorMessage error={login.error} />
			<Button type="submit" disabled={login.isPending}>
				로그인
			</Button>
			<a className="rounded border border-gray-400 px-4 py-2 text-center" href={`${API_BASE_URL}/oauth2/authorization/google`}>
				구글로 로그인
			</a>
			<a className="rounded bg-yellow-300 px-4 py-2 text-center text-black" href={`${API_BASE_URL}/oauth2/authorization/kakao`}>
				카카오로 로그인
			</a>
			<Link className="text-center text-sm underline" href="/signup">
				이메일로 가입하기
			</Link>
		</form>
	);
}
