import OrderDetailView from "@/views/OrderDetailView";

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
	return <OrderDetailView orderId={Number((await params).id)} />;
}
