import Link from "next/link";

export default function NotFound() {
	return (
		<div className="flex flex-col items-center gap-4 py-10">
			<p>찾는 페이지가 없습니다.</p>
			<Link className="underline" href="/">
				상품 목록으로
			</Link>
		</div>
	);
}
