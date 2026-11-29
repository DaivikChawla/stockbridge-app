import { Suspense } from "react";

import { TwinPage } from "@/features/twin/twin-page";

// Signed-in pages render in the browser only (the session token lives there), so there is no server segment to
// prefetch; opt out of instant-navigation validation rather than render an empty shell on the server.
export const instant = false;

export default function Page() {
  // useSearchParams (the ?shop= drawer) needs a Suspense boundary for prerendering.
  return (
    <Suspense>
      <TwinPage />
    </Suspense>
  );
}
