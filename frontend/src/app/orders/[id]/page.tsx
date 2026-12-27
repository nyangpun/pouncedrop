import { parseId } from "@/shared/lib/parseId";
import OrderDetailView from "@/views/OrderDetailView";

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
	return <OrderDetailView orderId={parseId((await params).id)} />;
}
