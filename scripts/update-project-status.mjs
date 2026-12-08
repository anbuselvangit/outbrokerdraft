#!/usr/bin/env node
/**
 * Safe, zero-dependency automated updater for root PROJECT_STATUS.md.
 *
 * Mandatory Safeguards:
 *  1. Strictly preserves all curated engineering sections outside the 4 AUTO-STATUS marker blocks.
 *  2. Never promotes features/tasks to Completed automatically.
 *  3. Normalizes CI results strictly to PASS | FAIL | BLOCKED | SKIPPED | NOT EXECUTED (never fake PASS).
 *  4. Preserves historical audit rows (previous commit hashes, versions, and past CI outcomes).
 *  5. Aborts without writing if PROJECT_STATUS.md or any marker pair is missing/malformed.
 */

import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';

const MARKERS = ['META', 'CI_EVIDENCE', 'AUDIT_HISTORY', 'RECENT_COMMITS'];
const MAX_HISTORY_ROWS = 50;

function parseArgs(argv) {
  const args = { dryRun: false, statusFile: 'PROJECT_STATUS.md' };
  for (let i = 0; i < argv.length; i += 1) {
    const token = argv[i];
    if (token === '--dry-run') {
      args.dryRun = true;
    } else if (token === '--status-file' && argv[i + 1]) {
      args.statusFile = argv[i + 1];
      i += 1;
    }
  }
  return args;
}

function escapeCell(value) {
  return String(value ?? '')
    .replaceAll('|', '\\|')
    .replace(/\r?\n/g, ' ')
    .trim();
}

function normalizeStatus(raw) {
  const value = String(raw ?? '').trim().toUpperCase();
  if (value === 'PASS' || value === 'SUCCESS') return 'PASS';
  if (value === 'FAIL' || value === 'FAILURE') return 'FAIL';
  if (value === 'BLOCKED' || value === 'CANCELLED' || value === 'TIMED_OUT') return 'BLOCKED';
  if (value === 'SKIPPED') return 'SKIPPED';
  return 'NOT EXECUTED';
}

function runGit(args, cwd) {
  try {
    return execFileSync('git', args, {
      cwd,
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
    }).trim();
  } catch {
    return null;
  }
}

function readTextIfExists(filePath) {
  try {
    return fs.readFileSync(filePath, 'utf8');
  } catch {
    return null;
  }
}

function parseVersions(rootDir) {
  // Backend pom.xml
  const pomXml = readTextIfExists(path.join(rootDir, 'outbroker-backend', 'pom.xml')) ?? '';
  const artifactVersionMatch = pomXml.match(
    /<artifactId>outbroker-backend<\/artifactId>\s*<version>([^<]+)<\/version>/
  );
  const springBootVersionMatch = pomXml.match(
    /<artifactId>spring-boot-starter-parent<\/artifactId>\s*<version>([^<]+)<\/version>/
  );
  const javaVersionMatch = pomXml.match(/<java\.version>([^<]+)<\/java\.version>/);

  const backendArtifactVersion = artifactVersionMatch?.[1]?.trim() || 'unknown';
  const springBootVersion = springBootVersionMatch?.[1]?.trim() || 'unknown';
  const javaVersion = javaVersionMatch?.[1]?.trim() || '21';

  // Backend application.yml
  const appYml =
    readTextIfExists(
      path.join(rootDir, 'outbroker-backend', 'src', 'main', 'resources', 'application.yml')
    ) ?? '';
  const runtimeVersionMatch = appYml.match(/^\s*version:\s*([^\s#]+)/m);
  const backendRuntimeVersion = runtimeVersionMatch?.[1]?.trim() || 'unknown';

  // Admin Web package.json
  let webVersion = 'unknown';
  let reactVersion = 'unknown';
  let viteVersion = 'unknown';
  let tsVersion = 'unknown';
  let vitestVersion = 'unknown';
  const pkgRaw = readTextIfExists(path.join(rootDir, 'outbroker-admin-web', 'package.json'));
  if (pkgRaw) {
    try {
      const pkg = JSON.parse(pkgRaw);
      webVersion = pkg.version || 'unknown';
      const deps = { ...(pkg.dependencies || {}), ...(pkg.devDependencies || {}) };
      const clean = (v) => (v ? String(v).replace(/^[^\d]*/, '') : 'unknown');
      reactVersion = clean(deps.react);
      viteVersion = clean(deps.vite);
      tsVersion = clean(deps.typescript);
      vitestVersion = clean(deps.vitest);
    } catch {
      // keep defaults
    }
  }

  // Android app/build.gradle.kts
  const gradleKts = readTextIfExists(path.join(rootDir, 'app', 'build.gradle.kts')) ?? '';
  const androidVersionName = gradleKts.match(/versionName\s*=\s*"([^"]+)"/)?.[1] || 'unknown';
  const androidVersionCode = gradleKts.match(/versionCode\s*=\s*(\d+)/)?.[1] || 'unknown';
  const androidAppId = gradleKts.match(/applicationId\s*=\s*"([^"]+)"/)?.[1] || 'unknown';
  const compileSdk =
    gradleKts.match(/compileSdk\s*=\s*([0-9.]+)/)?.[1] ||
    gradleKts.match(/compileSdk\s*\{\s*version\s*=\s*release\(([^)]+)\)/)?.[1] ||
    gradleKts.match(/compileSdk\s+([0-9.]+)/)?.[1] ||
    'unknown';
  const minSdk = gradleKts.match(/minSdk\s*=\s*(\d+)/)?.[1] || 'unknown';

  return {
    backendArtifactVersion,
    springBootVersion,
    javaVersion,
    backendRuntimeVersion,
    webVersion,
    reactVersion,
    viteVersion,
    tsVersion,
    vitestVersion,
    androidVersionName,
    androidVersionCode,
    androidAppId,
    compileSdk,
    minSdk,
  };
}

function collectGitInfo(rootDir) {
  const fullSha = runGit(['rev-parse', 'HEAD'], rootDir);
  if (!fullSha) {
    return {
      available: false,
      fullSha: 'Unavailable in local workspace snapshot (auto-populated by GitHub Actions on push to main)',
      shortSha: 'local-snapshot',
      commitDate: new Date().toISOString().replace(/\.\d{3}Z$/, 'Z'),
      commitAuthor: 'N/A',
      branch: process.env.GITHUB_REF_NAME || 'main',
      recentCommits: [],
    };
  }

  const shortSha = fullSha.slice(0, 7);
  const commitDate =
    runGit(['log', '-1', '--format=%cI'], rootDir) ||
    new Date().toISOString().replace(/\.\d{3}Z$/, 'Z');
  const commitAuthor = runGit(['log', '-1', '--format=%an'], rootDir) || 'unknown';
  const branch =
    process.env.GITHUB_REF_NAME || runGit(['rev-parse', '--abbrev-ref', 'HEAD'], rootDir) || 'main';

  const logRaw = runGit(['log', '-n', '10', '--format=%H\t%cI\t%an\t%s'], rootDir) || '';
  const recentCommits = logRaw
    .split('\n')
    .filter(Boolean)
    .map((line) => {
      const [sha, date, author, ...subjectParts] = line.split('\t');
      return {
        sha: sha || '',
        shortSha: (sha || '').slice(0, 7),
        date: date || '',
        author: author || '',
        subject: subjectParts.join(' '),
      };
    });

  return {
    available: true,
    fullSha,
    shortSha,
    commitDate,
    commitAuthor,
    branch,
    recentCommits,
  };
}

function getMarkerBounds(content, name) {
  const startTag = `<!-- AUTO-STATUS:${name}:START -->`;
  const endTag = `<!-- AUTO-STATUS:${name}:END -->`;
  const startIdx = content.indexOf(startTag);
  const secondStartIdx = content.indexOf(startTag, startIdx + startTag.length);
  const endIdx = content.indexOf(endTag);
  const secondEndIdx = content.indexOf(endTag, endIdx + endTag.length);

  if (startIdx === -1 || endIdx === -1) {
    throw new Error(`Missing required marker block for AUTO-STATUS:${name}. Aborting safely.`);
  }
  if (secondStartIdx !== -1 || secondEndIdx !== -1) {
    throw new Error(`Duplicate marker block detected for AUTO-STATUS:${name}. Aborting safely.`);
  }
  if (endIdx < startIdx) {
    throw new Error(`Malformed/inverted marker block for AUTO-STATUS:${name}. Aborting safely.`);
  }

  return {
    startTag,
    endTag,
    innerStart: startIdx + startTag.length,
    innerEnd: endIdx,
  };
}

function stripMarkerBodies(content) {
  let stripped = content;
  for (const name of MARKERS) {
    const { startTag, endTag, innerStart, innerEnd } = getMarkerBounds(stripped, name);
    stripped =
      stripped.slice(0, innerStart) +
      `\n<AUTO-BODY:${name}>\n` +
      stripped.slice(innerEnd);
    void startTag;
    void endTag;
  }
  return stripped;
}

function replaceMarkerBody(content, name, body) {
  const { innerStart, innerEnd } = getMarkerBounds(content, name);
  return `${content.slice(0, innerStart)}\n${body.trim()}\n${content.slice(innerEnd)}`;
}

function extractMarkerBody(content, name) {
  const { innerStart, innerEnd } = getMarkerBounds(content, name);
  return content.slice(innerStart, innerEnd).trim();
}

function collectCiStatuses() {
  const backendCompile = normalizeStatus(process.env.BACKEND_COMPILE_STATUS);
  const backendUnit = normalizeStatus(process.env.BACKEND_UNIT_STATUS);
  const backendIntegration = normalizeStatus(process.env.BACKEND_INTEGRATION_STATUS);
  const adminWebTest = normalizeStatus(process.env.ADMIN_WEB_TEST_STATUS);
  const adminWebBuild = normalizeStatus(process.env.ADMIN_WEB_BUILD_STATUS);
  const androidCompile = normalizeStatus(process.env.ANDROID_COMPILE_STATUS);
  const androidUnit = normalizeStatus(process.env.ANDROID_UNIT_STATUS);

  const summarize = (statuses) => {
    if (statuses.includes('FAIL')) return 'FAIL';
    if (statuses.every((s) => s === 'PASS')) return 'PASS';
    if (statuses.includes('BLOCKED')) return 'BLOCKED';
    if (statuses.includes('PASS') && statuses.some((s) => s !== 'PASS')) return 'PARTIAL';
    if (statuses.every((s) => s === 'SKIPPED')) return 'SKIPPED';
    return 'NOT EXECUTED';
  };

  return {
    backendCompile,
    backendUnit,
    backendIntegration,
    adminWebTest,
    adminWebBuild,
    androidCompile,
    androidUnit,
    backendOverall: summarize([backendCompile, backendUnit]),
    adminWebOverall: summarize([adminWebTest, adminWebBuild]),
    androidOverall: summarize([androidCompile, androidUnit]),
  };
}

function buildMetaBlock(git, versions, nowIso) {
  const serverUrl = process.env.GITHUB_SERVER_URL;
  const repo = process.env.GITHUB_REPOSITORY;
  const runId = process.env.GITHUB_RUN_ID;
  const workflowSource =
    serverUrl && repo && runId
      ? `[GitHub Actions Run #${runId}](${serverUrl}/${repo}/actions/runs/${runId})`
      : 'Automated Status Script (local invocation)';

  const commitDisplay = git.available ? `\`${git.fullSha}\`` : `\`${git.fullSha}\``;

  return [
    '| Metadata Field | Value |',
    '| :--- | :--- |',
    `| **Report Last Updated (UTC)** | \`${nowIso}\` |`,
    `| **Git Branch** | \`${escapeCell(git.branch)}\` |`,
    `| **Inspected Git Commit Hash** | ${commitDisplay} |`,
    `| **Inspected Commit Date (UTC)** | \`${escapeCell(git.commitDate)}\` |`,
    `| **Inspected Commit Author** | \`${escapeCell(git.commitAuthor)}\` |`,
    `| **Last Recorded Upstream Baseline Commit** | \`0e374dde5b8ae7c152538434f113fb18983347cd\` (\`2026-12-07\`, from \`OUTBROKER_PHASE2_TEST_REPORT.md\`) |`,
    `| **Update Source** | ${workflowSource} |`,
    '',
    '### Component Versions (Parsed From Repository Manifests)',
    '',
    '| Component | Manifest Source | Version / Runtime |',
    '| :--- | :--- | :--- |',
    `| **Backend Artifact** | \`outbroker-backend/pom.xml\` | \`${escapeCell(versions.backendArtifactVersion)}\` (Spring Boot \`${escapeCell(versions.springBootVersion)}\`, Java \`${escapeCell(versions.javaVersion)}\`) |`,
    `| **Backend Runtime Tag** | \`outbroker-backend/src/main/resources/application.yml\` | \`${escapeCell(versions.backendRuntimeVersion)}\` |`,
    `| **Admin Web Console** | \`outbroker-admin-web/package.json\` | \`${escapeCell(versions.webVersion)}\` (React \`${escapeCell(versions.reactVersion)}\`, Vite \`${escapeCell(versions.viteVersion)}\`, TypeScript \`${escapeCell(versions.tsVersion)}\`, Vitest \`${escapeCell(versions.vitestVersion)}\`) |`,
    `| **Android Customer App** | \`app/build.gradle.kts\` | \`versionName = "${escapeCell(versions.androidVersionName)}"\` (\`versionCode = ${escapeCell(versions.androidVersionCode)}\`, \`applicationId = ${escapeCell(versions.androidAppId)}\`, \`compileSdk = ${escapeCell(versions.compileSdk)}\`, \`minSdk = ${escapeCell(versions.minSdk)}\`) |`,
  ].join('\n');
}

function buildCiEvidenceBlock(ci, nowIso) {
  const detail = (envName, fallback) => escapeCell(process.env[envName] || fallback);

  return [
    `### Latest Verified Execution Summary (\`${nowIso}\` — Automated CI Verification)`,
    '',
    '| Suite / Check | Verification Tier | Status | Exact Executed Evidence / Constraint |',
    '| :--- | :--- | :--- | :--- |',
    `| **Android Kotlin Compile (\`./gradlew :app:compileDebugKotlin\`)** | Unit Tested (Build) | **${ci.androidCompile}** | ${detail('ANDROID_COMPILE_DETAIL', 'Executed in GitHub Actions Android verification job')} |`,
    `| **Android JVM & Robolectric Tests (\`./gradlew :app:testDebugUnitTest\`)** | Unit Tested | **${ci.androidUnit}** | ${detail('ANDROID_UNIT_DETAIL', 'Executed in GitHub Actions Android verification job')} |`,
    `| **Admin Web Vitest Suite (\`npm test -- --run\`)** | Unit Tested (mocked \`fetch\`) | **${ci.adminWebTest}** | ${detail('ADMIN_WEB_TEST_DETAIL', 'Executed in GitHub Actions Admin Web verification job')} |`,
    `| **Admin Web Production Build (\`tsc -b && vite build\`)** | Unit Tested (Build) | **${ci.adminWebBuild}** | ${detail('ADMIN_WEB_BUILD_DETAIL', 'Executed in GitHub Actions Admin Web verification job')} |`,
    `| **Backend Maven Compile (\`mvn -B test-compile\`)** | Unit Tested (Build) | **${ci.backendCompile}** | ${detail('BACKEND_COMPILE_DETAIL', 'Executed in GitHub Actions Backend verification job')} |`,
    `| **Backend Unit Tests (\`mvn -B test -Dtest=!*IntegrationTest\`)** | Unit Tested | **${ci.backendUnit}** | ${detail('BACKEND_UNIT_DETAIL', 'Blocked automatically if test-compile fails; never reported PASS without execution')} |`,
    `| **Backend Integration Tests (\`mvn -B test -Dtest=*IntegrationTest\`)** | Integration Tested | **${ci.backendIntegration}** | ${detail('BACKEND_INTEGRATION_DETAIL', 'PostgreSQL/Flyway Testcontainers suite; blocked if compile fails')} |`,
    `| **End-to-End Runtime Verification (Android + Admin Web + Live Backend)** | Runtime Verified | **NOT EXECUTED** | Requires live running Android client, Admin Web client, and deployed Spring Boot + PostgreSQL stack |`,
  ].join('\n');
}

function buildRecentCommitsBlock(git, nowIso) {
  const lines = [
    `### Recent Commits on \`${escapeCell(git.branch)}\``,
    '',
    '| Commit SHA | Date (UTC) | Author | Subject |',
    '| :--- | :--- | :--- | :--- |',
  ];

  if (!git.available || git.recentCommits.length === 0) {
    lines.push(
      `| \`Unavailable locally\` | \`${nowIso}\` | \`N/A\` | Local workspace snapshot has no \`.git\` directory; GitHub Actions automatically populates recent commits on push to \`main\`. |`
    );
  } else {
    for (const commit of git.recentCommits) {
      lines.push(
        `| \`${escapeCell(commit.shortSha)}\` | \`${escapeCell(commit.date)}\` | \`${escapeCell(commit.author)}\` | ${escapeCell(commit.subject)} |`
      );
    }
  }

  return lines.join('\n');
}

function buildAuditHistoryBlock(existingBlock, git, versions, ci, nowIso) {
  const header = [
    '| Date (UTC) | Commit SHA | Versions (Backend / Web / Android) | Backend CI | Admin Web CI | Android CI | Notes |',
    '| :--- | :--- | :--- | :--- | :--- | :--- | :--- |',
  ];

  // Parse existing data rows so historical records are strictly preserved
  const existingRows = existingBlock
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line.startsWith('|') && line.endsWith('|'))
    .slice(2); // skip header + separator

  const versionSummary = `\`${escapeCell(versions.backendArtifactVersion)}\` (\`${escapeCell(versions.backendRuntimeVersion)}\`) / \`${escapeCell(versions.webVersion)}\` / \`${escapeCell(versions.androidVersionName)}\``;
  const runNote = process.env.GITHUB_RUN_ID
    ? `Automated CI run #${process.env.GITHUB_RUN_ID} (Integration: ${ci.backendIntegration}).`
    : `Local updater invocation (Integration: ${ci.backendIntegration}).`;

  const shaCell = `\`${escapeCell(git.shortSha)}\``;
  const newRow = `| \`${nowIso}\` | ${shaCell} | ${versionSummary} | \`${ci.backendOverall}\` (compile: ${ci.backendCompile}, unit: ${ci.backendUnit}) | \`${ci.adminWebOverall}\` (test: ${ci.adminWebTest}, build: ${ci.adminWebBuild}) | \`${ci.androidOverall}\` (compile: ${ci.androidCompile}, unit: ${ci.androidUnit}) | ${escapeCell(runNote)} |`;

  // Deduplicate exact same commit SHA while preserving all prior historical commits
  const filteredHistory = existingRows.filter((row) => {
    const cells = row.split('|').map((c) => c.trim());
    return cells[2] !== shaCell;
  });

  // Always preserve baseline 0e374dd row even if history grows beyond MAX_HISTORY_ROWS
  const merged = [newRow, ...filteredHistory];
  let bounded = merged.slice(0, MAX_HISTORY_ROWS);
  const baselineRow = filteredHistory.find((r) => r.includes('`0e374dd`'));
  if (baselineRow && !bounded.includes(baselineRow)) {
    bounded = [...bounded.slice(0, MAX_HISTORY_ROWS - 1), baselineRow];
  }

  return [...header, ...bounded].join('\n');
}

function main() {
  const args = parseArgs(process.argv.slice(2));
  const rootDir = process.cwd();
  const statusPath = path.resolve(rootDir, args.statusFile);

  const originalContent = readTextIfExists(statusPath);
  if (!originalContent) {
    console.error(`ERROR: ${statusPath} does not exist. Refusing to create or overwrite blindly.`);
    process.exit(1);
  }

  // Validate all 4 marker blocks exist before doing any work
  for (const name of MARKERS) {
    getMarkerBounds(originalContent, name);
  }

  const nowIso = new Date().toISOString().replace(/\.\d{3}Z$/, 'Z');
  const git = collectGitInfo(rootDir);
  const versions = parseVersions(rootDir);
  const ci = collectCiStatuses();

  const existingHistoryBody = extractMarkerBody(originalContent, 'AUDIT_HISTORY');

  let updated = originalContent;
  updated = replaceMarkerBody(updated, 'META', buildMetaBlock(git, versions, nowIso));
  updated = replaceMarkerBody(updated, 'CI_EVIDENCE', buildCiEvidenceBlock(ci, nowIso));
  updated = replaceMarkerBody(
    updated,
    'AUDIT_HISTORY',
    buildAuditHistoryBlock(existingHistoryBody, git, versions, ci, nowIso)
  );
  updated = replaceMarkerBody(updated, 'RECENT_COMMITS', buildRecentCommitsBlock(git, nowIso));

  // Hard invariant check: curated content outside the 4 marker blocks MUST be byte-for-byte identical
  if (stripMarkerBodies(originalContent) !== stripMarkerBodies(updated)) {
    console.error('ERROR: Safety check failed — curated content outside AUTO-STATUS markers changed. Aborting.');
    process.exit(1);
  }

  if (args.dryRun) {
    console.log('DRY-RUN OK: All 4 AUTO-STATUS markers validated and curated sections preserved byte-for-byte.');
    console.log(
      JSON.stringify(
        {
          statusFile: args.statusFile,
          gitAvailable: git.available,
          shortSha: git.shortSha,
          versions,
          ci,
        },
        null,
        2
      )
    );
    return;
  }

  if (updated === originalContent) {
    console.log('No changes to PROJECT_STATUS.md.');
    return;
  }

  fs.writeFileSync(statusPath, updated, 'utf8');
  console.log(`Updated ${args.statusFile} safely (curated sections preserved).`);
}

main();
