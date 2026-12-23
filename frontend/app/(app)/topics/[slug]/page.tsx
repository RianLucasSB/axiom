import type { Metadata } from "next";
import { Suspense } from "react";
import { MasteryProvider } from "@/components/mastery";
import { TopicDetail } from "./topic-detail";

export const metadata: Metadata = { title: "Topic Detail — Axiom" };

export default function TopicDetailPage({ params }: PageProps<"/topics/[slug]">) {
  return (
    <Suspense>
      <MasteryProvider>
        <TopicDetailForSlug params={params} />
      </MasteryProvider>
    </Suspense>
  );
}

async function TopicDetailForSlug({ params }: Pick<PageProps<"/topics/[slug]">, "params">) {
  const { slug } = await params;
  // A key descarta o estado do Topic anterior ao navegar para um pré-requisito.
  return <TopicDetail key={slug} slug={slug} />;
}
