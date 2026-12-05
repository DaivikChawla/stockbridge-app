"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";

import { homeFor } from "@/components/shell/nav";
import { sessionStore } from "@/lib/auth";
import { useHydrated } from "@/lib/store";

/** "/" sends each role to its home (the session lives in the browser): the admin to the route book. */
export default function Home() {
  const hydrated = useHydrated();
  const session = sessionStore.use();
  const router = useRouter();
  useEffect(() => {
    if (!hydrated) return;
    router.replace(session ? homeFor(session.me.user.role) : "/login");
  }, [hydrated, session, router]);
  return null;
}
