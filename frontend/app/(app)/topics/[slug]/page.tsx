import type { Metadata } from "next";
import { Suspense } from "react";

export const metadata: Metadata = { title: "Topic Detail — Axiom" };

export default function TopicDetailPage({ params }: PageProps<"/topics/[slug]">) {
  return (
    <>
      <h1>Topic Detail</h1>
      <Suspense>
        <TopicDetailPlaceholder params={params} />
      </Suspense>
    </>
  );
}

async function TopicDetailPlaceholder({ params }: Pick<PageProps<"/topics/[slug]">, "params">) {
  const { slug } = await params;
  return (
    <p>
      Em construção: <code>{slug}</code>
    </p>
  );
}
