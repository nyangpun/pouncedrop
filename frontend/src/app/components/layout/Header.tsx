import Link from "next/link";

export default function Header() {
	return (
		<header className="fixed bg-white border-b inset-x-0">
			<nav className="px-3 h-16 flex items-center">
				<Link href="/">PounceDrop</Link>
			</nav>
		</header>
	);
}
