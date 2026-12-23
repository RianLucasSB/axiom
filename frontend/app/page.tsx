import { BackendStatus } from "./backend-status";
import { SessionPanel } from "./session-panel";

export default function Home() {
  return (
    <>
      <h1>Axiom</h1>
      <p>
        Personal Learning System — em construção. Esta página é um placeholder
        até as primeiras telas do V1 existirem.
      </p>
      <SessionPanel />
      <BackendStatus />
    </>
  );
}
