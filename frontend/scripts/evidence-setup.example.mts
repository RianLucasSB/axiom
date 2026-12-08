// Exemplo de hook de setup para `pnpm evidence:shot --setup <arquivo>`.
// Roda antes da navegação para a rota capturada, com o mesmo browser/contexto:
// use-o para autenticar e semear dados via API real (nunca mocks).
//
//   pnpm evidence:shot /goals goals-preenchido --setup scripts/evidence-setup.example.mts
//
// Copie este arquivo e adapte. Os passos abaixo são ilustrativos: ajuste
// endpoints e payloads aos que existirem no backend.

import type { EvidenceSetup } from "./evidence-shot.mts";

const setup: EvidenceSetup = async ({ context, page }) => {
  // 1. Autenticar: cookies/headers ficam no contexto e valem para a captura.
  //    Ex.: await page.request.post("/api/auth/login", { data: { ... } });
  //    ou: await context.addCookies([{ name: "session", value: "...", url: baseURL }]);

  // 2. Semear dados pela API (o proxy /api/* do Next encaminha ao backend).
  //    Ex.: await page.request.post("/api/goals", { data: { description: "Vaga de FDE" } });

  // 3. Estado só do browser (ex.: localStorage) exige uma página na origem.
  //    Ex.: await page.goto("/"); await page.evaluate(() => localStorage.setItem("k", "v"));

  void context;
  void page;
};

export default setup;
