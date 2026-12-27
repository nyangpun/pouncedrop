import SignupForm from "@/features/auth/SignupForm";

export default function Page() {
	return (
		<div className="mx-auto flex max-w-sm flex-col gap-4">
			<h1 className="text-2xl font-bold">회원가입</h1>
			<SignupForm />
		</div>
	);
}
