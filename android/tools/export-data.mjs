/**
 * 题库 / 知识点卡片导出脚本
 *
 * 用途：把网页版的 bank.js（RAW_BANK）和 graph/ 下的图谱数据，导出成
 *       Android App assets/ 里可直接读取的 JSON。网页版仍是题库唯一数据源，
 *       App 只读这些 JSON —— 这就是「预留通道」：以后加题只改 bank.js 后重跑本脚本。
 *
 * 运行：node android/tools/export-data.mjs
 * 产物：android/ChemPractice/src/main/assets/questions.json
 *       android/ChemPractice/src/main/assets/kp-cards.json
 */
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const toolsDir = path.dirname(__filename);
const root = path.resolve(toolsDir, '..', '..'); // chem-site/
const assetsDir = path.resolve(toolsDir, '..', 'ChemPractice', 'src', 'main', 'assets');

function read(rel) {
  const p = path.join(root, rel);
  if (!fs.existsSync(p)) throw new Error(`找不到文件：${p}`);
  return fs.readFileSync(p, 'utf8');
}

// 在隔离沙箱里执行 bank.js，取出 RAW_BANK（该文件只有常量声明，无副作用）
function loadRawBank() {
  const code = read('bank.js');
  const ctx = {};
  vm.createContext(ctx);
  vm.runInContext(code + '\n;globalThis.__bank = RAW_BANK;', ctx, { timeout: 5000 });
  if (!ctx.__bank) throw new Error('bank.js 未导出 RAW_BANK');
  return ctx.__bank;
}

const bank = loadRawBank();
const graph = JSON.parse(read('graph/graph.json'));
const labels = JSON.parse(read('graph/kp-labels.json'));

// ---- 1. 题库 ----
let count = 0;
for (const key of ['knowledge', 'experiment', 'exam']) {
  if (!Array.isArray(bank[key])) throw new Error(`RAW_BANK.${key} 不是数组`);
  count += bank[key].length;
}
const questions = {
  meta: {
    source: 'bank.js',
    exportedAt: new Date().toISOString(),
    total: count,
    knowledge: bank.knowledge.length,
    experiment: bank.experiment.length,
    exam: (bank.exam || []).length,
  },
  knowledge: bank.knowledge,
  experiment: bank.experiment,
  exam: bank.exam || [],
};

// ---- 2. 知识点卡片 ----
// 以 graph.json 的 nodes 为主（字段最全），kp-labels.json 补充兜底（题目 kp 可能未在 nodes 里）
const cards = {};
for (const n of graph.nodes || []) {
  cards[n.id] = {
    id: n.id,
    label: n.label || labels[n.id]?.label || n.id,
    type: n.type || labels[n.id]?.type || '',
    module: n.module || labels[n.id]?.module || '',
    ...(n.desc ? { desc: n.desc } : {}),
    ...(n.formula ? { formula: n.formula } : {}),
    ...(n.equation ? { equation: n.equation } : {}),
    ...(n.condition ? { condition: n.condition } : {}),
    ...(n.phenomenon ? { phenomenon: n.phenomenon } : {}),
    ...(n.note ? { note: n.note } : {}),
    ...(n.props ? { props: n.props } : {}),
    ...(n.points ? { points: n.points } : {}),
  };
}
for (const [id, l] of Object.entries(labels)) {
  if (!cards[id]) cards[id] = { id, label: l.label || id, type: l.type || '', module: l.module || '' };
}

// 校验：题目里引用的 kp 是否都有卡片（缺失的记 null，UI 侧按 id 兜底显示）
const kpIds = new Set();
for (const key of ['knowledge', 'experiment']) {
  for (const q of bank[key]) for (const kp of q.kp || []) kpIds.add(kp);
}
const missing = [...kpIds].filter((id) => !cards[id]);

fs.mkdirSync(assetsDir, { recursive: true });
const qPath = path.join(assetsDir, 'questions.json');
const kPath = path.join(assetsDir, 'kp-cards.json');
fs.writeFileSync(qPath, JSON.stringify(questions, null, 2), 'utf8');
fs.writeFileSync(kPath, JSON.stringify(cards, null, 2), 'utf8');

console.log(`题目：knowledge=${bank.knowledge.length} experiment=${bank.experiment.length} 共 ${count}`);
console.log(`知识点卡片：${Object.keys(cards).length}（题目引用 ${kpIds.size} 个，缺失 ${missing.length}）`);
if (missing.length) console.warn('  未匹配 kp：', missing.slice(0, 20).join(', '));
console.log(`已写出：${qPath}`);
console.log(`已写出：${kPath}`);
