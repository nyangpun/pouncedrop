"use client";

import { useProduct } from "@/entities/product";
import QueuePanel from "@/widgets/QueuePanel";
import { formatDateTime, formatDuration, formatPrice } from "@/shared/lib/format";
import { useRemainingSeconds } from "@/shared/lib/useRemainingSeconds";
import { ErrorMessage, Notice } from "@/shared/ui";

function OpenTimer({ openAt }: { openAt: string }) {
	const seconds = useRemainingSeconds(openAt);
	return (
		<p>
			{formatDateTime(openAt)} 오픈{seconds !== null && seconds > 0 && ` (${formatDuration(seconds)} 남음)`}
		</p>
	);
}

export default function ProductDetailView({ productId }: { productId: number }) {
	const product = useProduct(productId);

	if (product.isPending) {
		return <Notice>불러오는 중</Notice>;
	}
	if (!product.data) {
		return <ErrorMessage error={product.error} />;
	}
	const { name, description, price, maxPerOrder, openAt, totalQuantity, remainingQuantity } = product.data;
	return (
		<article className="flex flex-col gap-4">
			<h1 className="text-2xl font-bold">{name}</h1>
			<p className="whitespace-pre-wrap">{description}</p>
			<p className="text-xl">{formatPrice(price)}</p>
			<OpenTimer openAt={openAt} />
			<p>
				{remainingQuantity === 0 ? "품절" : `${totalQuantity}개 중 ${remainingQuantity}개 남음`} · 한 번에 {maxPerOrder}
				개까지
			</p>
			<QueuePanel product={product.data} />
		</article>
	);
}
