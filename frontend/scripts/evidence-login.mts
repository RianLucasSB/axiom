// Hook para `pnpm evidence:shot --setup`: entra pelo login local, na API real.
// Exige um usuário existente (ver "Usuários" em backend/README.md):
//
//   EVIDENCE_EMAIL=... EVIDENCE_PASSWORD=... \
//     pnpm evidence:shot / home-logado --setup scripts/evidence-login.mts

import type { EvidenceSetup } from "./evidence-shot.mts";

const setup: EvidenceSetup = async ({ context, page, baseURL }) => {
  const email = process.env.EVIDENCE_EMAIL;
  const password = process.env.EVIDENCE_PASSWORD;
  if (!email || !password) throw new Error("defina EVIDENCE_EMAIL e EVIDENCE_PASSWORD");

  // Um GET qualquer devolve o cookie XSRF-TOKEN, exigido em header nos POSTs.
  await page.request.get("/api/auth/methods");
  const cookies = await context.cookies(baseURL);
  const token = cookies.find((cookie) => cookie.name === "XSRF-TOKEN")?.value ?? "";
  const response = await page.request.post("/api/auth/login", {
    data: { email, password },
    headers: { "X-XSRF-TOKEN": token },
  });
  if (!response.ok()) throw new Error(`login respondeu HTTP ${response.status()}`);
};

export default setup;
