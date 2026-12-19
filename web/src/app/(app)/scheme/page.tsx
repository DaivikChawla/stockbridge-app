import { Suspense } from "react";

import { SchemePage } from "@/features/scheme/scheme-page";

// Signed-in pages render in the browser only (the session token lives there); see twin/page.tsx.
export const instant = false;

export default function Page() {
  // Same shape as the other signed-in pages.
  return (
    <Suspense>
      <SchemePage />
    </Suspense>
  );
}
