"use client";

import { useProduct } from "@/entities/product";
import QueuePanel from "@/widgets/QueuePanel";
import { formatDateTime, formatDuration, formatPrice } from "@/shared/lib/format";
import { useRemainingSeconds } from "@/shared/lib/useRemainingSeconds";
import { Notice } from "@/shared/ui";
import QueryError from "@/shared/ui/QueryError";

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
		return <QueryError error={product.error} onRetry={product.refetch} />;
	}
	const { name, description, price, maxPerOrder, maxPerUser, openAt, totalQuantity, remainingQuantity } = product.data;
	return (
		<article className="flex flex-col gap-4">
			<h1 className="text-2xl font-bold">{name}</h1>
			<p className="whitespace-pre-wrap">{description}</p>
			<p className="text-xl">{formatPrice(price)}</p>
			<OpenTimer openAt={openAt} />
			<p>
				{remainingQuantity === 0 ? (
					<strong className="text-red-700">품절</strong>
				) : (
					`${totalQuantity}개 중 ${remainingQuantity}개 남음`
				)}
			</p>
			<p>
				한 번에 {maxPerOrder}개, 한 사람이 모두 {maxPerUser}개까지 살 수 있습니다.
			</p>
			<QueuePanel product={product.data} />
		</article>
	);
}
