import fs from "node:fs";
import path from "node:path";
import { execFileSync } from "node:child_process";

const webDir = path.resolve("shield-track-web");
const requiredFiles = [
  "index.html",
  "invite.html",
  "styles.css",
  "viewer.js",
  "portal.js",
  "chat-media.js",
  "firebase-loader.js",
  "firebase-config.example.js",
  "manifest.webmanifest",
  "assets/elite-guard-logo.png",
  "assets/favicon-32.png",
  "assets/apple-touch-icon.png",
  "assets/icon-192.png",
  "assets/icon-512.png"
];

let failed = false;
const fail = (msg) => {
  console.error("FAIL:", msg);
  failed = true;
};

// 1. Required files check
for (const rel of requiredFiles) {
  const full = path.join(webDir, rel);
  if (!fs.existsSync(full) || fs.statSync(full).size === 0) {
    fail(`Missing or empty file: shield-track-web/${rel}`);
  }
}

// 2. JSON config checks
for (const jsonRel of ["firebase.json", ".firebaserc", "shield-track-web/manifest.webmanifest"]) {
  try {
    const parsed = JSON.parse(fs.readFileSync(jsonRel, "utf8"));
    if (jsonRel === "firebase.json" && parsed.hosting?.public !== "shield-track-web") {
      fail("firebase.json hosting.public must equal 'shield-track-web'");
    }
    if (jsonRel === ".firebaserc" && parsed.projects?.default !== "elite-gaurd") {
      fail(".firebaserc projects.default must equal 'elite-gaurd'");
    }
  } catch (err) {
    fail(`Invalid JSON in ${jsonRel}: ${err.message}`);
  }
}

// 3. JavaScript syntax checks (ES modules + classic script)
for (const jsFile of ["firebase-loader.js", "portal.js", "chat-media.js", "viewer.js", "firebase-config.example.js"]) {
  const full = path.join(webDir, jsFile);
  if (!fs.existsSync(full)) continue;
  try {
    execFileSync(process.execPath, ["--check", full], { stdio: "pipe" });
  } catch (err) {
    fail(`Syntax error in shield-track-web/${jsFile}: ${err.stderr?.toString() || err.message}`);
  }
}

// 4. HTML asset & secret scan
const secretPatterns = [/BEGIN PRIVATE KEY/, /service_account/, /client_email.*iam\.gserviceaccount/];
for (const htmlFile of ["index.html", "invite.html"]) {
  const full = path.join(webDir, htmlFile);
  if (!fs.existsSync(full)) continue;
  const html = fs.readFileSync(full, "utf8");
  for (const match of html.matchAll(/(?:src|href)="(assets\/[^"]+|styles\.css|manifest\.webmanifest|[^"]+\.js)"/g)) {
    const target = path.join(webDir, match[1]);
    if (!fs.existsSync(target)) {
      fail(`${htmlFile} references missing local asset: ${match[1]}`);
    }
  }
  for (const re of secretPatterns) {
    if (re.test(html)) fail(`${htmlFile} appears to contain private credential text`);
  }
}
for (const jsFile of ["firebase-loader.js", "portal.js", "chat-media.js", "viewer.js", "firebase-config.example.js"]) {
  const full = path.join(webDir, jsFile);
  if (!fs.existsSync(full)) continue;
  const src = fs.readFileSync(full, "utf8");
  for (const re of secretPatterns) {
    if (re.test(src)) fail(`${jsFile} appears to contain private credential text`);
  }
}

if (failed) {
  process.exit(1);
}
console.log("PASS: shield-track-web production bundle & Firebase Hosting config verified.");
