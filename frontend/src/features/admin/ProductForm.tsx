"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { orderKeys } from "@/entities/order";
import { type Product, productKeys } from "@/entities/product";
import { apiSend } from "@/shared/api/client";
import { fromKoreanInput, toKoreanInput } from "@/shared/lib/format";
import { Button, ErrorMessage, Field } from "@/shared/ui";

type Props = { product?: Product; onSaved?: (product: Product) => void };

/** product가 있으면 수정, 없으면 등록이다. 등록할 때만 재고를 함께 받는다. */
export default function ProductForm({ product, onSaved }: Props) {
	const queryClient = useQueryClient();
	const save = useMutation({
		mutationFn: (json: Record<string, unknown>) =>
			product
				? apiSend<Product>("PUT", `/api/v1/admin/products/${product.id}`, { json })
				: apiSend<Product>("POST", "/api/v1/admin/products", { json }),
		onSuccess: (saved) => {
			queryClient.invalidateQueries({ queryKey: productKeys.all });
			queryClient.invalidateQueries({ queryKey: orderKeys.all });
			onSaved?.(saved);
		},
	});

	return (
		<form
			className="flex flex-col gap-3"
			onSubmit={(event) => {
				event.preventDefault();
				const data = new FormData(event.currentTarget);
				save.mutate({
					name: String(data.get("name")),
					description: String(data.get("description")),
					price: Number(data.get("price")),
					maxPerOrder: Number(data.get("maxPerOrder")),
					maxPerUser: Number(data.get("maxPerUser")),
					openAt: fromKoreanInput(String(data.get("openAt"))),
					...(product ? {} : { totalQuantity: Number(data.get("totalQuantity")) }),
				});
			}}
		>
			<Field label="이름" name="name" maxLength={100} defaultValue={product?.name} required />
			<label className="flex flex-col gap-1 text-sm">
				설명
				<textarea
					className="rounded border border-gray-400 px-3 py-2 text-base"
					name="description"
					rows={3}
					maxLength={2000}
					defaultValue={product?.description}
				/>
			</label>
			<Field label="가격 (원)" name="price" type="number" min={1} max={100_000_000} defaultValue={product?.price} required />
			<Field
				label="한 번에 주문할 수 있는 수량"
				name="maxPerOrder"
				type="number"
				min={1}
				max={100}
				defaultValue={product?.maxPerOrder ?? 1}
				required
			/>
			<Field
				label="한 사람이 살 수 있는 수량"
				name="maxPerUser"
				type="number"
				min={1}
				max={1_000_000}
				defaultValue={product?.maxPerUser ?? 1}
				required
			/>
			<Field
				label="오픈 시각 (한국 시각)"
				name="openAt"
				type="datetime-local"
				step={1}
				min="2000-01-02T00:00:00"
				max="2099-12-31T23:59:59"
				defaultValue={product && toKoreanInput(product.openAt)}
				required
			/>
			{!product && <Field label="총 재고" name="totalQuantity" type="number" min={0} max={1_000_000} required />}
			<ErrorMessage error={save.error} />
			{save.isSuccess && <p role="status">저장했습니다.</p>}
			<Button type="submit" disabled={save.isPending}>
				{product ? "상품 정보 저장" : "상품 등록"}
			</Button>
		</form>
	);
}
