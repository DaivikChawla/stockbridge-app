import { Suspense } from "react";

import { WhatIfPage } from "@/features/whatif/whatif-page";

// Signed-in pages render in the browser only (the session token lives there); see twin/page.tsx.
export const instant = false;

export default function Page() {
  // useSearchParams needs a Suspense boundary for prerendering.
  return (
    <Suspense>
      <WhatIfPage />
    </Suspense>
  );
}
