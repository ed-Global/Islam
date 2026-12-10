import fs from "node:fs";
import path from "node:path";

const TAFSIR_TAG = "v1.2.3";
const EDITION_SLUG = "ar-tafsir-muyassar";
const BASE_URL = `https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@${TAFSIR_TAG}/tafsir`;
const MAX_RETRIES = 3;

const ROOT_DIR = path.resolve(import.meta.dirname, "..");
const QURAN_PATH = path.join(ROOT_DIR, "app", "src", "main", "assets", "data", "quran.json");
const TAFSIR_DIR = path.join(ROOT_DIR, "app", "src", "main", "assets", "data", "tafsir", EDITION_SLUG);

async function fetchTextWithRetry(url, label) {
  let lastError;
  for (let attempt = 1; attempt <= MAX_RETRIES; attempt++) {
    try {
      const response = await fetch(url);
      if (!response.ok) {
        throw new Error(`HTTP ${response.status} for ${url}`);
      }
      return await response.text();
    } catch (err) {
      lastError = err;
      if (attempt < MAX_RETRIES) {
        await new Promise((r) => setTimeout(r, 400 * attempt));
      }
    }
  }
  throw new Error(`Failed ${label} after ${MAX_RETRIES} attempts: ${lastError?.message}`);
}

function extractAyahEntries(parsed) {
  if (Array.isArray(parsed)) return parsed;
  if (parsed && Array.isArray(parsed.ayahs)) return parsed.ayahs;
  throw new Error("Unexpected tafsir JSON schema: neither root Array nor { ayahs: Array }");
}

function validateSurahTafsir(rawText, surah) {
  const parsed = JSON.parse(rawText);
  const entries = extractAyahEntries(parsed);
  if (entries.length !== surah.total_verses) {
    throw new Error(
      `Surah ${surah.id} (${surah.name}) ayah count mismatch: tafsir has ${entries.length}, quran.json has ${surah.total_verses}`,
    );
  }
  const seenAyahs = new Set();
  let emptyTextCount = 0;
  for (const item of entries) {
    if (typeof item.ayah !== "number" || typeof item.text !== "string") {
      throw new Error(`Surah ${surah.id} has malformed tafsir item: ${JSON.stringify(item)}`);
    }
    if (item.text.trim().length === 0) {
      emptyTextCount++;
    }
    seenAyahs.add(item.ayah);
  }
  for (let ayahNum = 1; ayahNum <= surah.total_verses; ayahNum++) {
    if (!seenAyahs.has(ayahNum)) {
      throw new Error(`Surah ${surah.id} is missing tafsir entry for ayah ${ayahNum}`);
    }
  }
  return { count: entries.length, emptyTextCount };
}

async function main() {
  if (!fs.existsSync(QURAN_PATH)) {
    throw new Error(`Missing quran.json at ${QURAN_PATH}. Run scripts/copy-quran.mjs first.`);
  }
  const quran = JSON.parse(fs.readFileSync(QURAN_PATH, "utf8"));
  if (!Array.isArray(quran) || quran.length !== 114) {
    throw new Error(`Invalid quran.json at ${QURAN_PATH}`);
  }

  fs.mkdirSync(TAFSIR_DIR, { recursive: true });

  // Verify pinned edition exists on editions.json when fetching is needed
  let verifiedEditions = false;
  let downloaded = 0;
  let skipped = 0;
  let totalEmptyTexts = 0;

  for (const surah of quran) {
    const outPath = path.join(TAFSIR_DIR, `${surah.id}.json`);
    if (fs.existsSync(outPath)) {
      try {
        const existingRaw = fs.readFileSync(outPath, "utf8");
        const { emptyTextCount } = validateSurahTafsir(existingRaw, surah);
        totalEmptyTexts += emptyTextCount;
        skipped++;
        continue;
      } catch (err) {
        console.warn(`[fetch-tafsir] Re-downloading surah ${surah.id}: ${err.message}`);
      }
    }

    if (!verifiedEditions) {
      const edRaw = await fetchTextWithRetry(`${BASE_URL}/editions.json`, "editions.json");
      const editions = JSON.parse(edRaw);
      const match = Array.isArray(editions) && editions.find((e) => e.slug === EDITION_SLUG);
      if (!match) {
        throw new Error(`Edition ${EDITION_SLUG} not found in ${BASE_URL}/editions.json`);
      }
      verifiedEditions = true;
    }

    const url = `${BASE_URL}/${EDITION_SLUG}/${surah.id}.json`;
    const raw = await fetchTextWithRetry(url, `surah ${surah.id}`);
    const { emptyTextCount } = validateSurahTafsir(raw, surah);
    totalEmptyTexts += emptyTextCount;
    fs.writeFileSync(outPath, raw, "utf8");
    downloaded++;
  }

  console.log(
    `[fetch-tafsir] Verified all 114 surahs for ${EDITION_SLUG}@${TAFSIR_TAG} (downloaded=${downloaded}, skipped=${skipped}, emptyMergedEntries=${totalEmptyTexts})`,
  );
}

main().catch((err) => {
  console.error(`[fetch-tafsir] FATAL: ${err.message}`);
  process.exit(1);
});
