import { DeliveryPage } from "@/features/delivery/delivery-page";

// Signed-in pages render in the browser only (the session token lives there); see twin/page.tsx.
export const instant = false;

export default function Page() {
  return <DeliveryPage />;
}
