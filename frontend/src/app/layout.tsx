import type { Metadata } from "next";
import Header from "@/widgets/Header";
import "./globals.css";
import Providers from "./providers";

export const metadata: Metadata = {
	title: "PounceDrop",
	description: "게임 굿즈 한정판 선주문",
};

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
	return (
		<html lang="ko">
			<body>
				<Providers>
					<Header />
					<main className="mx-auto max-w-4xl px-4 py-8">{children}</main>
				</Providers>
			</body>
		</html>
	);
}
