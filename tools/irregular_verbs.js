// Irregular past forms of RiTa's verbs, for PoetWrite's base-form lookup.
const {RiTa} = require("/home/claude/research/ritajs/node_modules/rita"); RiTa.SILENT = true;
(async () => {
  const verbs = await RiTa.search({pos: "vb", limit: 100000});
  const out = new Map();
  for (const v of verbs) {
    if (!/^[a-z]+$/.test(v)) continue;
    for (const f of [RiTa.conjugate(v, {tense: RiTa.PAST}), RiTa.pastPart(v)]) {
      if (!f || !/^[a-z]+$/.test(f) || f === v || f.endsWith("ed")) continue;
      if (!out.has(f)) out.set(f, v);
    }
  }
  require("fs").writeFileSync("/home/claude/research/irregular.tsv",
      [...out].sort().map(([f, v]) => f + "\t" + v).join("\n") + "\n");
  console.log(verbs.length, "verbs,", out.size, "irregular forms");
})();
