import type { Metadata } from "next";
import styles from "./dashboard.module.css";
import { NextTopicsCard } from "./next-topics-card";
import { RecentSessionsCard } from "./recent-sessions-card";
import { TrackProgressCard } from "./track-progress-card";
import { WeekHoursCard } from "./week-hours-card";

export const metadata: Metadata = { title: "Dashboard — Axiom" };

/** Só compõe os cards. Cada um busca os próprios dados e trata o próprio carregamento e erro. */
export default function DashboardPage() {
  return (
    <>
      <h1>Dashboard</h1>
      <div className={styles.cards}>
        <NextTopicsCard />
        <WeekHoursCard />
        <TrackProgressCard />
        <RecentSessionsCard />
      </div>
    </>
  );
}
