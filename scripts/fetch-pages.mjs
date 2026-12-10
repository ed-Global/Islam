import fs from "node:fs";
import path from "node:path";

const SOURCE_URL = "https://api.alquran.cloud/v1/quran/quran-uthmani";
const MAX_RETRIES = 3;
const EXPECTED_TOTAL_VERSES = 6236;
const EXPECTED_MIN_PAGE = 1;
const EXPECTED_MAX_PAGE = 604;

const ROOT_DIR = path.resolve(import.meta.dirname, "..");
const QURAN_PATH = path.join(ROOT_DIR, "app", "src", "main", "assets", "data", "quran.json");
const PAGES_PATH = path.join(ROOT_DIR, "app", "src", "main", "assets", "data", "pages.json");

const REFERENCE_SPOTS = [
  ["1:1", 1],
  ["2:1", 2],
  ["2:255", 42],
  ["18:1", 293],
  ["36:1", 440],
  ["67:1", 562],
];

async function fetchJsonWithRetry(url) {
  let lastError;
  for (let attempt = 1; attempt <= MAX_RETRIES; attempt++) {
    try {
      const res = await fetch(url);
      if (!res.ok) {
        throw new Error(`HTTP ${res.status} for ${url}`);
      }
      return await res.json();
    } catch (err) {
      lastError = err;
      if (attempt < MAX_RETRIES) {
        await new Promise((r) => setTimeout(r, 500 * attempt));
      }
    }
  }
  throw new Error(`Failed to fetch ${url} after ${MAX_RETRIES} attempts: ${lastError?.message}`);
}

function validatePagesMap(pagesMap, quranData) {
  const keys = Object.keys(pagesMap);
  if (keys.length !== EXPECTED_TOTAL_VERSES) {
    throw new Error(`Expected ${EXPECTED_TOTAL_VERSES} verse keys in pages.json, got ${keys.length}`);
  }

  let prevPage = 0;
  const seenPages = new Set();
  let count = 0;

  for (const surah of quranData) {
    for (const verse of surah.verses) {
      const key = `${surah.id}:${verse.id}`;
      const page = pagesMap[key];
      if (!Number.isInteger(page) || page < EXPECTED_MIN_PAGE || page > EXPECTED_MAX_PAGE) {
        throw new Error(`Invalid page value for ${key}: ${page}`);
      }
      if (page < prevPage) {
        throw new Error(`Non-monotonic page sequence at ${key}: page ${page} < previous ${prevPage}`);
      }
      prevPage = page;
      seenPages.add(page);
      count++;
    }
  }

  if (count !== EXPECTED_TOTAL_VERSES) {
    throw new Error(`Expected ${EXPECTED_TOTAL_VERSES} ordered verses, verified ${count}`);
  }

  if (pagesMap["1:1"] !== EXPECTED_MIN_PAGE) {
    throw new Error(`Expected first verse 1:1 on page ${EXPECTED_MIN_PAGE}, got ${pagesMap["1:1"]}`);
  }
  if (pagesMap["114:6"] !== EXPECTED_MAX_PAGE) {
    throw new Error(`Expected last verse 114:6 on page ${EXPECTED_MAX_PAGE}, got ${pagesMap["114:6"]}`);
  }

  for (let p = EXPECTED_MIN_PAGE; p <= EXPECTED_MAX_PAGE; p++) {
    if (!seenPages.has(p)) {
      throw new Error(`Missing page number ${p} in 1..604 coverage check`);
    }
  }

  const report = REFERENCE_SPOTS.map(([k, expected]) => {
    const actual = pagesMap[k];
    return `${k}=${actual}${actual === expected ? " (OK)" : ` (expected ${expected})`}`;
  });
  return { count, uniquePages: seenPages.size, report };
}

async function main() {
  if (!fs.existsSync(QURAN_PATH)) {
    throw new Error(`Missing quran.json at ${QURAN_PATH}. Run scripts/copy-quran.mjs first.`);
  }
  const quranData = JSON.parse(fs.readFileSync(QURAN_PATH, "utf8"));
  if (!Array.isArray(quranData) || quranData.length !== 114) {
    throw new Error(`Invalid quran.json at ${QURAN_PATH}`);
  }

  if (fs.existsSync(PAGES_PATH)) {
    try {
      const existing = JSON.parse(fs.readFileSync(PAGES_PATH, "utf8"));
      const check = validatePagesMap(existing, quranData);
      console.log(
        `[fetch-pages] Already exists and valid (${check.count} verses, ${check.uniquePages} pages). Spots: ${check.report.join(", ")}`,
      );
      return;
    } catch (err) {
      console.warn(`[fetch-pages] Existing pages.json invalid, re-fetching: ${err.message}`);
    }
  }

  console.log(`[fetch-pages] Fetching page mapping from ${SOURCE_URL}...`);
  const payload = await fetchJsonWithRetry(SOURCE_URL);
  const apiSurahs = payload?.data?.surahs;
  if (!Array.isArray(apiSurahs) || apiSurahs.length !== 114) {
    throw new Error(`Unexpected response from alquran.cloud: surahs=${apiSurahs?.length}`);
  }

  // Extract ONLY (surah:ayah -> page) integers; never copy verse text from this source.
  const pagesMap = {};
  for (const apiSurah of apiSurahs) {
    const surahNum = apiSurah.number;
    if (!Array.isArray(apiSurah.ayahs)) {
      throw new Error(`Missing ayahs array for surah ${surahNum}`);
    }
    for (const ayah of apiSurah.ayahs) {
      const ayahNum = ayah.numberInSurah;
      const pageNum = ayah.page;
      pagesMap[`${surahNum}:${ayahNum}`] = pageNum;
    }
  }

  const check = validatePagesMap(pagesMap, quranData);
  fs.mkdirSync(path.dirname(PAGES_PATH), { recursive: true });
  fs.writeFileSync(PAGES_PATH, JSON.stringify(pagesMap), "utf8");
  console.log(
    `[fetch-pages] Saved valid pages.json (${check.count} verses, ${check.uniquePages} pages). Spots: ${check.report.join(", ")}`,
  );
}

main().catch((err) => {
  console.error(`[fetch-pages] FATAL: ${err.message}`);
  process.exit(1);
});
