// Captura um screenshot de uma rota da aplicação rodando, para anexar como
// evidência numa issue do Linear (ver "Regra de verificabilidade" no CLAUDE.md).
//
// Uso:  pnpm evidence:shot <rota> <nome> [--setup <arquivo>] [--viewport-only]
//
//   <rota>           caminho relativo à base (ex.: "/", "/goals")
//   <nome>           nome do arquivo, sem extensão → .evidence/<nome>.png
//   --setup <arq>    módulo (.mjs/.mts) cujo export default roda antes da
//                    navegação: autenticar, semear dados, setar cookies etc.
//                    Também aceito via EVIDENCE_SETUP.
//   --viewport-only  captura só a área visível (padrão: página inteira)
//
// Variáveis de ambiente:
//   EVIDENCE_BASE_URL  base da aplicação (padrão http://localhost:3000)
//   EVIDENCE_SETUP     igual a --setup
//
// A aplicação precisa estar no ar (pnpm dev); o script não a sobe.

import { mkdir } from "node:fs/promises";
import path from "node:path";
import { pathToFileURL, fileURLToPath } from "node:url";
import { chromium } from "playwright";
import type { BrowserContext, Page } from "playwright";

export type EvidenceSetupContext = {
  page: Page;
  context: BrowserContext;
  baseURL: string;
};

export type EvidenceSetup = (ctx: EvidenceSetupContext) => Promise<void> | void;

type Options = {
  route: string;
  name: string;
  setup?: string;
  fullPage: boolean;
};

const USAGE =
  "Uso: pnpm evidence:shot <rota> <nome> [--setup <arquivo>] [--viewport-only]";

// .evidence/ fica na raiz do repositório (ignorada pelo git).
const scriptDir = path.dirname(fileURLToPath(import.meta.url));
const evidenceDir = path.resolve(scriptDir, "..", "..", ".evidence");

function parseArgs(argv: string[]): Options {
  const positional: string[] = [];
  let setup = process.env.EVIDENCE_SETUP || undefined;
  let fullPage = true;

  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg === "--setup") {
      setup = argv[++i];
      if (!setup) throw new Error("--setup exige um arquivo");
    } else if (arg === "--viewport-only") {
      fullPage = false;
    } else if (arg.startsWith("--")) {
      throw new Error(`opção desconhecida: ${arg}`);
    } else {
      positional.push(arg);
    }
  }

  const [route, name] = positional;
  if (!route || !name || positional.length > 2) throw new Error(USAGE);
  if (!route.startsWith("/")) throw new Error(`rota deve começar com "/": ${route}`);
  if (!/^[\w.-]+$/.test(name)) {
    throw new Error(`nome inválido (use letras, números, "-", "_", "."): ${name}`);
  }

  return { route, name, setup, fullPage };
}

async function loadSetup(file: string): Promise<EvidenceSetup> {
  const mod = await import(pathToFileURL(path.resolve(file)).href);
  if (typeof mod.default !== "function") {
    throw new Error(`${file} precisa exportar uma função default`);
  }
  return mod.default as EvidenceSetup;
}

async function main() {
  const opts = parseArgs(process.argv.slice(2));
  const baseURL = process.env.EVIDENCE_BASE_URL ?? "http://localhost:3000";
  const url = new URL(opts.route, baseURL).href;
  const out = path.join(evidenceDir, `${opts.name}.png`);

  const setup = opts.setup ? await loadSetup(opts.setup) : undefined;

  await mkdir(evidenceDir, { recursive: true });
  const browser = await chromium.launch();
  try {
    const context = await browser.newContext({
      baseURL,
      viewport: { width: 1280, height: 800 },
    });
    const page = await context.newPage();

    if (setup) {
      console.log(`setup: ${opts.setup}`);
      await setup({ page, context, baseURL });
    }

    const response = await page.goto(url, { waitUntil: "networkidle" });
    const status = response?.status() ?? 0;
    if (status >= 400) {
      console.warn(`aviso: ${url} respondeu HTTP ${status} (capturando mesmo assim)`);
    }

    await page.screenshot({ path: out, fullPage: opts.fullPage });
    console.log(`${url} → ${out} (HTTP ${status})`);
  } finally {
    await browser.close();
  }
}

main().catch((err: unknown) => {
  console.error(err instanceof Error ? err.message : err);
  process.exit(1);
});
