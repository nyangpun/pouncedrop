import AdminOrderTable from "@/widgets/AdminOrderTable";

export default function Page() {
	return (
		<div className="flex flex-col gap-4">
			<h1 className="text-2xl font-bold">전체 주문</h1>
			<AdminOrderTable />
		</div>
	);
}
