import type { Metadata } from "next";
import { Suspense } from "react";
import { StudySession } from "./study-session";

export const metadata: Metadata = { title: "Study Session — Axiom" };

export default function StudySessionPage({ params }: PageProps<"/session/[id]">) {
  return (
    <Suspense>
      <StudySessionForId params={params} />
    </Suspense>
  );
}

async function StudySessionForId({ params }: Pick<PageProps<"/session/[id]">, "params">) {
  const { id } = await params;
  // A key descarta o estado da sessão anterior ao navegar para outra.
  return <StudySession key={id} id={id} />;
}
