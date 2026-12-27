import { parseId } from "@/shared/lib/parseId";
import AdminProductDetailView from "@/views/AdminProductDetailView";

export default async function Page({ params }: { params: Promise<{ id: string }> }) {
	return <AdminProductDetailView productId={parseId((await params).id)} />;
}
