import type { Metadata } from "next";
import { Suspense } from "react";

export const metadata: Metadata = { title: "Study Session — Axiom" };

export default function StudySessionPage({ params }: PageProps<"/session/[id]">) {
  return (
    <>
      <h1>Study Session</h1>
      <Suspense>
        <StudySessionPlaceholder params={params} />
      </Suspense>
    </>
  );
}

async function StudySessionPlaceholder({ params }: Pick<PageProps<"/session/[id]">, "params">) {
  const { id } = await params;
  return (
    <p>
      Em construção: <code>{id}</code>
    </p>
  );
}
