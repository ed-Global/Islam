import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";

const QURAN_VERSION = "3.1.2";
const ROOT_DIR = path.resolve(import.meta.dirname, "..");
const TARGET_PATH = path.join(ROOT_DIR, "app", "src", "main", "assets", "data", "quran.json");

function validateQuranJson(rawText) {
  const data = JSON.parse(rawText);
  if (!Array.isArray(data) || data.length !== 114) {
    throw new Error(`Invalid quran.json: expected 114 surahs, got ${Array.isArray(data) ? data.length : typeof data}`);
  }
  for (let i = 0; i < data.length; i++) {
    const surah = data[i];
    if (surah.id !== i + 1 || !Array.isArray(surah.verses) || surah.verses.length !== surah.total_verses) {
      throw new Error(`Invalid surah entry at index ${i} (id=${surah?.id})`);
    }
  }
  return data.length;
}

async function main() {
  if (fs.existsSync(TARGET_PATH)) {
    try {
      const existing = fs.readFileSync(TARGET_PATH, "utf8");
      const count = validateQuranJson(existing);
      console.log(`[copy-quran] Already exists and valid (${count} surahs): ${TARGET_PATH}`);
      return;
    } catch (err) {
      console.warn(`[copy-quran] Existing file invalid, refreshing: ${err.message}`);
    }
  }

  fs.mkdirSync(path.dirname(TARGET_PATH), { recursive: true });

  const localNpmPath = path.join(ROOT_DIR, "node_modules", "quran-json", "dist", "quran.json");
  if (fs.existsSync(localNpmPath)) {
    const raw = fs.readFileSync(localNpmPath, "utf8");
    const count = validateQuranJson(raw);
    fs.writeFileSync(TARGET_PATH, raw, "utf8");
    console.log(`[copy-quran] Copied ${count} surahs from local node_modules to ${TARGET_PATH}`);
    return;
  }

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "quran-json-"));
  try {
    console.log(`[copy-quran] Packing quran-json@${QURAN_VERSION} from npm registry...`);
    const tarballName = execFileSync(
      "npm",
      ["pack", `quran-json@${QURAN_VERSION}`, "--silent"],
      { cwd: tmpDir, encoding: "utf8" },
    ).trim().split("\n").pop().trim();

    const tarballPath = path.join(tmpDir, tarballName);
    execFileSync("tar", ["-xzf", tarballPath, "-C", tmpDir, "package/dist/quran.json"]);

    const extractedPath = path.join(tmpDir, "package", "dist", "quran.json");
    const raw = fs.readFileSync(extractedPath, "utf8");
    const count = validateQuranJson(raw);
    fs.writeFileSync(TARGET_PATH, raw, "utf8");
    console.log(`[copy-quran] Saved unmodified quran.json (${count} surahs) to ${TARGET_PATH}`);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
}

main().catch((err) => {
  console.error(`[copy-quran] FATAL: ${err.message}`);
  process.exit(1);
});
