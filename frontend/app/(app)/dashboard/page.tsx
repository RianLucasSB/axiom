import type { Metadata } from "next";
import styles from "./dashboard.module.css";
import { RecentSessionsCard } from "./recent-sessions-card";
import { TrackProgressCard } from "./track-progress-card";
import { WeekHoursCard } from "./week-hours-card";
import { WhatToStudy } from "./what-to-study";

export const metadata: Metadata = { title: "Dashboard — Axiom" };

/** Só compõe os cards. Cada um busca os próprios dados e trata o próprio carregamento e erro. */
export default function DashboardPage() {
  return (
    <>
      <h1>Dashboard</h1>
      <div className={styles.cards}>
        <WhatToStudy />
        <WeekHoursCard />
        <TrackProgressCard />
        <RecentSessionsCard />
      </div>
    </>
  );
}
