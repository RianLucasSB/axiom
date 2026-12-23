// Operações de formatação do editor: funções puras sobre texto + seleção.
// Todas alternam (aplicar de novo desfaz) e devolvem markdown puro.

export type Format = "bold" | "italic" | "heading" | "list" | "code";

export type EditorState = {
  value: string;
  selectionStart: number;
  selectionEnd: number;
};

export function applyFormat(state: EditorState, format: Format): EditorState {
  switch (format) {
    case "bold":
    case "italic":
      return toggleEmphasis(state, format);
    case "heading":
      return toggleLinePrefix(state, "## ", /^#{1,6}[ \t]+/);
    case "list":
      return toggleLinePrefix(state, "- ", /^[-*+][ \t]+/);
    case "code":
      return toggleCode(state);
  }
}

/** Marcadores de bloco no início da linha: `# `, `- `, `1. `, `> `. */
const BLOCK_PREFIX = /^[ \t]*(?:(?:#{1,6}|[-*+]|\d+[.)]|>)[ \t]+)*/;

/** Limites [start, end) das linhas inteiras tocadas pela seleção. */
function lineRange({ value, selectionStart, selectionEnd }: EditorState) {
  // Seleção que termina logo após uma quebra não inclui a linha seguinte.
  const last =
    selectionEnd > selectionStart && value[selectionEnd - 1] === "\n"
      ? selectionEnd - 1
      : selectionEnd;
  const newline = value.indexOf("\n", last);
  return {
    start: selectionStart === 0 ? 0 : value.lastIndexOf("\n", selectionStart - 1) + 1,
    end: newline === -1 ? value.length : newline,
  };
}

// --- Negrito e itálico ---------------------------------------------------

type Emphasis = "bold" | "italic";

/** `*` = itálico, `**` = negrito, `***` = os dois. */
function hasEmphasis(stars: number, format: Emphasis) {
  return format === "bold" ? stars >= 2 : stars % 2 === 1;
}

const markerLength = (format: Emphasis) => (format === "bold" ? 2 : 1);

/** Remove do meio do texto os marcadores do formato, preservando os demais. */
function stripEmphasis(text: string, format: Emphasis) {
  return text.replace(/\\\*|\*+/g, (run: string, offset: number) => {
    if (run.startsWith("\\")) return run;
    const before = text[offset - 1] ?? " ";
    const after = text[offset + run.length] ?? " ";
    // Cercado por espaços é asterisco literal ("2 * 3"), não marcador.
    if (/\s/.test(before) && /\s/.test(after)) return run;
    return hasEmphasis(run.length, format) ? run.slice(markerLength(format)) : run;
  });
}

type Segment = { start: number; end: number; stars: number; active: boolean };

/** Delimita o miolo de [start, end) e conta os asteriscos em volta dele. */
function emphasisSegment(
  value: string,
  start: number,
  end: number,
  format: Emphasis,
): Segment {
  while (start < end && /\s/.test(value[start])) start++;
  while (end > start && /\s/.test(value[end - 1])) end--;
  while (start < end && value[start] === "*") start++;
  while (end > start && value[end - 1] === "*") end--;

  let left = 0;
  let right = 0;
  while (value[start - 1 - left] === "*") left++;
  while (value[end + right] === "*") right++;
  const stars = Math.min(left, right);

  const inner = value.slice(start, end);
  const active = hasEmphasis(stars, format) && stripEmphasis(inner, format) === inner;
  return { start, end, stars, active };
}

/** Texto da linha antes do cursor. */
function lineBefore(value: string, caret: number) {
  return value.slice(0, caret).split("\n").at(-1)!;
}

/**
 * Cursor no fim de um trecho formatado (`**abc|**`): clicar de novo sai do
 * trecho, pulando o marcador de fechamento. Devolve a nova posição ou null.
 */
function exitEmphasis(value: string, caret: number, format: Emphasis) {
  const closing = /^\*+/.exec(value.slice(caret))?.[0].length ?? 0;
  if (value[caret - 1] === "*" || !hasEmphasis(closing, format)) return null;
  const before = lineBefore(value, caret);
  const size = markerLength(format);
  const markers = (before.length - stripEmphasis(before, format).length) / size;
  return markers % 2 === 1 ? caret + size : null;
}

function toggleEmphasis(state: EditorState, format: Emphasis): EditorState {
  const { value, selectionStart, selectionEnd } = state;
  const segments: Segment[] = [];

  if (selectionStart === selectionEnd) {
    const exit = exitEmphasis(value, selectionStart, format);
    if (exit !== null) return { value, selectionStart: exit, selectionEnd: exit };
    segments.push(emphasisSegment(value, selectionStart, selectionEnd, format));
  } else {
    // Ênfase não atravessa blocos: formata cada linha, após o marcador de bloco.
    let lineStart = value.lastIndexOf("\n", selectionStart - 1) + 1;
    if (selectionStart === 0) lineStart = 0;
    while (lineStart < selectionEnd) {
      const newline = value.indexOf("\n", lineStart);
      const lineEnd = newline === -1 ? value.length : newline;
      const prefix = BLOCK_PREFIX.exec(value.slice(lineStart, lineEnd))![0].length;
      const start = Math.max(selectionStart, lineStart + prefix);
      const end = Math.min(selectionEnd, lineEnd);
      if (start < end && value.slice(start, end).trim() !== "") {
        segments.push(emphasisSegment(value, start, end, format));
      }
      lineStart = lineEnd + 1;
    }
  }
  if (segments.length === 0) return state;

  const remove = segments.every((segment) => segment.active);
  const size = markerLength(format);
  let result = "";
  let cursor = 0;
  let newStart = 0;
  let newEnd = 0;

  segments.forEach(({ start, end, stars, active }, index) => {
    const has = hasEmphasis(stars, format);
    const marker = "*".repeat(stars + (remove ? -size : active || has ? 0 : size));
    result += value.slice(cursor, start - stars) + marker;
    if (index === 0) newStart = result.length;
    result += stripEmphasis(value.slice(start, end), format);
    newEnd = result.length;
    result += marker;
    cursor = end + stars;
  });
  result += value.slice(cursor);

  return { value: result, selectionStart: newStart, selectionEnd: newEnd };
}

// --- Heading e lista -----------------------------------------------------

/** Marcador de heading ou de lista já existente, trocado ao mudar de formato. */
const HEADING_OR_LIST = /^(?:(?:#{1,6}|[-*+]|\d+[.)])[ \t]+)+/;

function toggleLinePrefix(
  state: EditorState,
  prefix: string,
  existing: RegExp,
): EditorState {
  const { value, selectionStart, selectionEnd } = state;
  const { start, end } = lineRange(state);
  const lines = value.slice(start, end).split("\n");
  const single = lines.length === 1;
  const isTarget = (line: string) => single || line.trim() !== "";
  const targets = lines.filter(isTarget);
  if (targets.length === 0) return state;

  const remove = targets.every((line) => existing.test(line.trimStart()));
  const text = lines
    .map((line) => {
      if (!isTarget(line)) return line;
      const indent = /^[ \t]*/.exec(line)![0];
      const body = line.slice(indent.length);
      return remove
        ? indent + body.replace(existing, "")
        : indent + prefix + body.replace(HEADING_OR_LIST, "");
    })
    .join("\n");

  const next = value.slice(0, start) + text + value.slice(end);
  if (selectionStart === selectionEnd) {
    // Sem seleção: o cursor acompanha o texto da linha.
    const caret = Math.max(start, selectionStart + text.length - (end - start));
    return { value: next, selectionStart: caret, selectionEnd: caret };
  }
  return { value: next, selectionStart: start, selectionEnd: start + text.length };
}

// --- Código --------------------------------------------------------------

function longestBacktickRun(text: string) {
  return Math.max(0, ...(text.match(/`+/g) ?? []).map((run) => run.length));
}

function toggleCode(state: EditorState): EditorState {
  const { start, end } = lineRange(state);
  return state.value.slice(start, end).includes("\n")
    ? toggleCodeBlock(state, start, end)
    : toggleInlineCode(state);
}

function toggleInlineCode(state: EditorState): EditorState {
  const { value } = state;
  let { selectionStart: start, selectionEnd: end } = state;
  while (start < end && /\s/.test(value[start])) start++;
  while (end > start && /\s/.test(value[end - 1])) end--;

  // Seleção inclui os próprios marcadores: `código`
  const wrapped = /^(`+)([^`]+)\1$/.exec(value.slice(start, end));
  if (wrapped) {
    const [, ticks, inner] = wrapped;
    start += ticks.length;
    end = start + inner.length;
  }

  let left = 0;
  let right = 0;
  while (value[start - 1 - left] === "`") left++;
  while (value[end + right] === "`") right++;
  const text = value.slice(start, end);

  // Cursor no fim do código (`abc|`): sai dele, como no negrito.
  if (start === end && left === 0 && right > 0) {
    const runs = lineBefore(value, start).match(/`+/g) ?? [];
    if (runs.filter((run) => run.length === right).length % 2 === 1) {
      return { value, selectionStart: start + right, selectionEnd: start + right };
    }
  }

  if (left > 0 && left === right && longestBacktickRun(text) !== left) {
    return {
      value: value.slice(0, start - left) + text + value.slice(end + right),
      selectionStart: start - left,
      selectionEnd: end - left,
    };
  }

  const ticks = "`".repeat(longestBacktickRun(text) + 1);
  // Conteúdo que encosta uma crase no marcador precisa de um espaço.
  const pad = text.startsWith("`") || text.endsWith("`") ? " " : "";
  const open = ticks + pad;
  return {
    value: value.slice(0, start) + open + text + pad + ticks + value.slice(end),
    selectionStart: start + open.length,
    selectionEnd: end + open.length,
  };
}

const FENCE_OPEN = /^`{3,}[^`]*$/;
const FENCE_CLOSE = /^`{3,}\s*$/;

function toggleCodeBlock(state: EditorState, start: number, end: number): EditorState {
  const { value } = state;
  const block = value.slice(start, end);
  const lines = block.split("\n");

  // Seleção inclui as cercas.
  if (FENCE_OPEN.test(lines[0]) && FENCE_CLOSE.test(lines[lines.length - 1])) {
    const inner = lines.slice(1, -1).join("\n");
    return {
      value: value.slice(0, start) + inner + value.slice(end),
      selectionStart: start,
      selectionEnd: start + inner.length,
    };
  }

  // Seleção é o miolo de um bloco: as cercas são as linhas vizinhas.
  const before = value.slice(0, start).split("\n").slice(0, -1);
  const after = value.slice(end).split("\n").slice(1);
  const opening = before.at(-1);
  const closing = after[0];
  const insideFence = before.filter((line) => /^`{3,}/.test(line)).length % 2 === 1;
  if (
    insideFence &&
    opening !== undefined &&
    closing !== undefined &&
    FENCE_OPEN.test(opening) &&
    FENCE_CLOSE.test(closing)
  ) {
    const from = start - opening.length - 1;
    return {
      value: value.slice(0, from) + block + value.slice(end + 1 + closing.length),
      selectionStart: from,
      selectionEnd: from + block.length,
    };
  }

  const fence = "`".repeat(Math.max(3, longestBacktickRun(block) + 1));
  const selectionStart = start + fence.length + 1;
  return {
    value: `${value.slice(0, start)}${fence}\n${block}\n${fence}${value.slice(end)}`,
    selectionStart,
    selectionEnd: selectionStart + block.length,
  };
}
