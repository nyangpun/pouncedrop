import { Button } from "./index";

type Props = { page: number; totalPages: number; onChange: (page: number) => void };

export default function Pagination({ page, totalPages, onChange }: Props) {
	if (totalPages <= 1) {
		return null;
	}
	return (
		<div className="flex items-center justify-center gap-4">
			<Button disabled={page === 0} onClick={() => onChange(page - 1)}>
				이전
			</Button>
			<span>
				{page + 1} / {totalPages}
			</span>
			<Button disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>
				다음
			</Button>
		</div>
	);
}
