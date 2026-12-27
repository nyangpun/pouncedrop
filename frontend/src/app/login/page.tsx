import LoginForm from "@/features/auth/LoginForm";

export default async function Page({ searchParams }: { searchParams: Promise<{ error?: string }> }) {
	const { error } = await searchParams;
	return (
		<div className="mx-auto flex max-w-sm flex-col gap-4">
			<h1 className="text-2xl font-bold">로그인</h1>
			{error === "oauth" && (
				<p role="alert" className="text-red-700">
					소셜 로그인에 실패했습니다. 다시 시도해 주세요.
				</p>
			)}
			<LoginForm />
		</div>
	);
}
