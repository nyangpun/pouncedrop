import ProductDetailView from "@/views/ProductDetailView";

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
	return <ProductDetailView productId={Number((await params).id)} />;
}
