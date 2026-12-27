"use client";

import { useMutation } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
import { apiSend } from "@/shared/api/client";
import { Button, ErrorMessage, Field } from "@/shared/ui";

export default function SignupForm() {
	const router = useRouter();
	const signup = useMutation({
		mutationFn: (json: Record<string, string>) => apiSend<void>("POST", "/api/v1/users", { json }),
		onSuccess: () => router.push("/login"),
	});

	return (
		<form
			className="flex flex-col gap-4"
			onSubmit={(event) => {
				event.preventDefault();
				const data = new FormData(event.currentTarget);
				signup.mutate({
					email: String(data.get("email")),
					password: String(data.get("password")),
					nickname: String(data.get("nickname")),
				});
			}}
		>
			<Field label="이메일" name="email" type="email" autoComplete="email" maxLength={255} required />
			<Field
				label="비밀번호 (8자 이상)"
				name="password"
				type="password"
				autoComplete="new-password"
				minLength={8}
				maxLength={64}
				required
			/>
			<Field label="닉네임" name="nickname" autoComplete="nickname" maxLength={50} required />
			<ErrorMessage error={signup.error} />
			<Button type="submit" disabled={signup.isPending}>
				가입하기
			</Button>
		</form>
	);
}
