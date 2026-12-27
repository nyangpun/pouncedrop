import type { ButtonHTMLAttributes, InputHTMLAttributes, ReactNode } from "react";

export function Button({ className = "", ...props }: ButtonHTMLAttributes<HTMLButtonElement>) {
	return (
		<button
			type="button"
			className={`rounded bg-black px-4 py-2 text-white disabled:cursor-not-allowed disabled:bg-gray-400 ${className}`}
			{...props}
		/>
	);
}

export function Field({ label, ...props }: InputHTMLAttributes<HTMLInputElement> & { label: string }) {
	return (
		<label className="flex flex-col gap-1 text-sm">
			{label}
			<input className="rounded border border-gray-400 px-3 py-2 text-base" {...props} />
		</label>
	);
}

export function ErrorMessage({ error }: { error: Error | null }) {
	return error ? (
		<p role="alert" className="text-red-700">
			{error.message}
		</p>
	) : null;
}

export function Notice({ children }: { children: ReactNode }) {
	return <p className="py-10 text-center text-gray-600">{children}</p>;
}
