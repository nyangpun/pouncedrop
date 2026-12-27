import { parseId } from "@/shared/lib/parseId";
import ProductDetailView from "@/views/ProductDetailView";

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
	return <ProductDetailView productId={parseId((await params).id)} />;
}
