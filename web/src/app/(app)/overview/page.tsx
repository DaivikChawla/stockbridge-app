import { OverviewPage } from "@/features/overview/overview-page";

// Signed-in pages render in the browser only (the session token lives there), so there is no server segment to
// prefetch; opt out of instant-navigation validation rather than render an empty shell on the server.
export const instant = false;

export default function Page() {
  return <OverviewPage />;
}
