import { describe, expect, it } from "vitest";
import { applyFormat, type Format } from "./format";

/** Aplica o formato num texto em que `[` e `]` marcam a seleção (`|` = cursor). */
function run(marked: string, format: Format) {
  const text = marked.replace("|", "[]");
  const selectionStart = text.indexOf("[");
  const selectionEnd = text.indexOf("]") - 1;
  const value = text.replace("[", "").replace("]", "");
  const next = applyFormat({ value, selectionStart, selectionEnd }, format);
  const selected = next.value.slice(next.selectionStart, next.selectionEnd);
  return (
    next.value.slice(0, next.selectionStart) +
    (selected === "" ? "|" : `[${selected}]`) +
    next.value.slice(next.selectionEnd)
  );
}

const cases: Record<Format, [name: string, input: string, expected: string][]> = {
  bold: [
    ["envolve a seleção", "um [dois] três", "um **[dois]** três"],
    ["desfaz com o miolo selecionado", "um **[dois]** três", "um [dois] três"],
    ["desfaz com os marcadores selecionados", "um [**dois**] três", "um [dois] três"],
    ["deixa espaços fora dos marcadores", "um[ dois ]três", "um **[dois]** três"],
    ["sem seleção, abre marcadores no cursor", "um |", "um **|**"],
    ["sem seleção, desfaz marcadores vazios", "um **|**", "um |"],
    ["no fim do trecho, sai do negrito", "um **dois|**", "um **dois**|"],
    ["no fim de negrito+itálico, sai só do negrito", "***a|***", "***a**|*"],
    ["antes de um negrito, abre outro", "a | **b**", "a **|** **b**"],
    ["soma ao itálico", "*[a]*", "***[a]***"],
    ["sai de negrito+itálico mantendo itálico", "***[a]***", "*[a]*"],
    ["une trechos já em negrito", "[**a** e **b**]", "**[a e b]**"],
    ["formata cada linha, após o marcador", "[- a\n\n- b]", "- **[a**\n\n- **b]**"],
    ["desfaz em várias linhas", "[- **a**\n- **b**]", "- [a\n- b]"],
    ["não mexe em asterisco literal", "[2 * 3]", "**[2 * 3]**"],
    ["só espaços: não muda", "a[  ]b", "a[  ]b"],
  ],
  italic: [
    ["envolve a seleção", "um [dois] três", "um *[dois]* três"],
    ["desfaz", "um *[dois]* três", "um [dois] três"],
    ["funciona no meio da palavra", "a[b]c", "a*[b]*c"],
    ["soma ao negrito", "**[a]**", "***[a]***"],
    ["preserva negrito interno", "[a **b** c]", "*[a **b** c]*"],
    ["sem seleção", "|", "*|*"],
    ["no fim do trecho, sai do itálico", "*a|*", "*a*|"],
  ],
  heading: [
    ["prefixa a linha do cursor", "um\ndo|is", "um\n## do|is"],
    ["desfaz", "## do|is", "do|is"],
    ["desfaz qualquer nível", "#### do|is", "do|is"],
    ["linha vazia", "|", "## |"],
    ["troca lista por heading", "- it|em", "## it|em"],
  ],
  list: [
    ["prefixa a linha do cursor", "it|em", "- it|em"],
    ["prefixa cada linha não vazia", "[a\n\nb]", "[- a\n\n- b]"],
    ["desfaz", "[- a\n- b]", "[a\nb]"],
    ["completa seleção mista", "[- a\nb]", "[- a\n- b]"],
    ["converte lista numerada", "[1. a\n2. b]", "[- a\n- b]"],
    ["preserva recuo", "  it|em", "  - it|em"],
    ["ignora a linha após a quebra final", "[a\n]b", "[- a]\nb"],
  ],
  code: [
    ["uma linha vira código inline", "use [x = 1] aqui", "use `[x = 1]` aqui"],
    ["desfaz inline", "use `[x = 1]` aqui", "use [x = 1] aqui"],
    ["desfaz inline com marcadores selecionados", "use [`x`] aqui", "use [x] aqui"],
    ["sem seleção", "|", "`|`"],
    ["no fim do trecho, sai do código", "`a|`", "`a`|"],
    ["conteúdo com crase usa marcador maior", "[a`b]", "``[a`b]``"],
    ["várias linhas viram bloco", "[a\nb]", "```\n[a\nb]\n```"],
    ["desfaz bloco pelo miolo", "x\n```js\n[a\nb]\n```\ny", "x\n[a\nb]\ny"],
    ["desfaz bloco com as cercas selecionadas", "[```\na\nb\n```]", "[a\nb]"],
    ["bloco com cerca interna usa cerca maior", "[a\n```\nb]", "````\n[a\n```\nb]\n````"],
  ],
};

for (const [format, list] of Object.entries(cases)) {
  describe(format, () => {
    it.each(list)("%s", (_name, input, expected) => {
      expect(run(input, format as Format)).toBe(expected);
    });
  });
}
