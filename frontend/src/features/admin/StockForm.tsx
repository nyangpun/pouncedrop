"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { orderKeys } from "@/entities/order";
import { type Product, productKeys } from "@/entities/product";
import { apiSend } from "@/shared/api/client";
import { Button, ErrorMessage, Field } from "@/shared/ui";

export default function StockForm({ product }: { product: Product }) {
	const queryClient = useQueryClient();
	const save = useMutation({
		mutationFn: (totalQuantity: number) =>
			apiSend<Product>("PUT", `/api/v1/admin/products/${product.id}/stock`, { json: { totalQuantity } }),
		onSuccess: () => {
			queryClient.invalidateQueries({ queryKey: productKeys.all });
			queryClient.invalidateQueries({ queryKey: orderKeys.all });
		},
	});

	return (
		<form
			className="flex flex-col gap-3"
			onSubmit={(event) => {
				event.preventDefault();
				save.mutate(Number(new FormData(event.currentTarget).get("totalQuantity")));
			}}
		>
			<Field
				label={`총 재고 (이미 팔린 ${product.totalQuantity - product.remainingQuantity}개보다 적게 정할 수 없습니다)`}
				name="totalQuantity"
				type="number"
				min={product.totalQuantity - product.remainingQuantity}
				max={1_000_000}
				defaultValue={product.totalQuantity}
				required
			/>
			<ErrorMessage error={save.error} />
			{save.isSuccess && <p role="status">저장했습니다.</p>}
			<Button type="submit" disabled={save.isPending}>
				재고 저장
			</Button>
		</form>
	);
}
