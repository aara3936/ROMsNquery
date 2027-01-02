(function () {
  const root = document.documentElement;
  const toggle = document.getElementById("themeToggle");
  const pointerGlow = document.getElementById("pointerGlow");
  const prefersReducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const themeStorageKey = "nextos_docs_theme";
  const langStorageKey = "nextos_docs_lang";
  const cacheStorageKey = "nextos_release_cache";
  const legacyCacheKeys = ["romsnquery_release_cache_v1", "romsnquery_release_cache_v2", "romsnquery_release_cache_v4", "romsnquery_release_cache_v5"];
  const FALLBACK_URL = "data/latest.json";

  // Purge legacy cache entries so stale metadata never resurrects.
  try {
    legacyCacheKeys.forEach(function (legacyKey) {
      window.localStorage.removeItem(legacyKey);
    });
  } catch (_) {
    // Ignore storage access errors.
  }

  // Safe DOM helpers (never use innerHTML for external or cached metadata).
  function clearNode(node) {
    while (node && node.firstChild) {
      node.removeChild(node.firstChild);
    }
  }

  function makeEl(tag, className, text) {
    const el = document.createElement(tag);
    if (className) el.className = className;
    if (text !== undefined && text !== null) el.textContent = String(text);
    return el;
  }

  function isSafeHttpsUrl(value) {
    if (typeof value !== "string" || !value.trim()) return false;
    try {
      const parsed = new URL(value.trim());
      return parsed.protocol === "https:";
    } catch (_) {
      return false;
    }
  }

  function hasUnsafeJsonKeys(value, depth) {
    if (depth > 20 || value === null || typeof value !== "object") return false;
    if (Array.isArray(value)) {
      return value.some(function (item) {
        return hasUnsafeJsonKeys(item, depth + 1);
      });
    }
    const keys = Object.keys(value);
    for (let i = 0; i < keys.length; i += 1) {
      const k = keys[i];
      if (k === "__proto__" || k === "constructor" || k === "prototype") return true;
      if (hasUnsafeJsonKeys(value[k], depth + 1)) return true;
    }
    return false;
  }

  function formatBytes(bytes) {
    if (typeof bytes !== "number" || !Number.isFinite(bytes) || bytes <= 0) return "\u2014";
    const units = ["B", "KB", "MB", "GB"];
    let size = bytes;
    let idx = 0;
    while (size >= 1024 && idx < units.length - 1) {
      size /= 1024;
      idx += 1;
    }
    return size.toFixed(idx === 0 ? 0 : 1) + " " + units[idx];
  }

  function formatDate(isoString) {
    if (!isoString) return "Pending";
    const d = new Date(isoString);
    if (Number.isNaN(d.getTime())) return String(isoString);
    return d.toLocaleDateString(undefined, { year: "numeric", month: "short", day: "numeric" });
  }

  function formatCount(count) {
    if (typeof count !== "number" || !Number.isFinite(count) || count < 0) return null;
    return count.toLocaleString();
  }

  function extractSha256(releaseObj, preferredAsset) {
    if (preferredAsset && typeof preferredAsset.digest === "string") {
      const match = preferredAsset.digest.match(/sha256:([a-fA-F0-9]{64})/);
      if (match) return match[1].toLowerCase();
    }
    if (preferredAsset && typeof preferredAsset.sha256 === "string" && preferredAsset.sha256.trim()) {
      return preferredAsset.sha256.trim();
    }
    if (releaseObj && typeof releaseObj.body === "string") {
      const tagged = releaseObj.body.match(/sha-?256[:\s`*=]+([a-fA-F0-9]{64})/i);
      if (tagged) return tagged[1].toLowerCase();
    }
    return "Not published in release notes";
  }

  function inferChannel(releaseObj) {
    if (releaseObj && releaseObj.channel) return String(releaseObj.channel);
    const label = ((releaseObj && releaseObj.tag_name) || "") + " " + ((releaseObj && releaseObj.name) || "");
    const lower = label.toLowerCase();
    if (lower.includes("beta") || lower.includes("cb")) return "Closed Beta";
    if (lower.includes("early") || lower.includes("alpha") || lower.includes("ea")) return "Early Access";
    if (releaseObj && releaseObj.prerelease) return "Early Access";
    return "Stable";
  }

  function channelBadgeClass(channel) {
    const lower = String(channel || "").toLowerCase();
    if (lower.includes("beta")) return "badge badge-indigo";
    if (lower.includes("early") || lower.includes("alpha")) return "badge badge-cyan";
    return "badge badge-emerald";
  }

  function parseNotesLines(notes) {
    if (Array.isArray(notes)) {
      return notes.map(function (line) {
        return String(line).trim();
      }).filter(Boolean);
    }
    if (typeof notes === "string" && notes.trim()) {
      return notes
        .split(/\r?\n/)
        .map(function (line) {
          return line.replace(/^[-*\u2022#\s]+/, "").replace(/\*\*/g, "").trim();
        })
        .filter(Boolean)
        .slice(0, 10);
    }
    return ["Release notes will appear here when a public release is published."];
  }

  function setText(id, value) {
    const el = document.getElementById(id);
    if (el) el.textContent = value;
  }

  // Theme handling
  function applyTheme(theme) {
    const valid = theme === "light" ? "light" : "dark";
    root.setAttribute("data-theme", valid);
    if (toggle) {
      toggle.setAttribute("aria-pressed", String(valid === "light"));
    }
  }

  try {
    const saved = window.localStorage.getItem(themeStorageKey);
    if (saved === "light" || saved === "dark") {
      applyTheme(saved);
    } else if (window.matchMedia("(prefers-color-scheme: light)").matches) {
      applyTheme("light");
    }
  } catch (_) {
    // Ignore storage access errors.
  }

  if (toggle) {
    toggle.addEventListener("click", function () {
      const next = root.getAttribute("data-theme") === "light" ? "dark" : "light";
      applyTheme(next);
      try {
        window.localStorage.setItem(themeStorageKey, next);
      } catch (_) {
        // Ignore storage errors.
      }
    });
  }

  // Full EN / Urdu (RTL) / Chinese localization engine (safe textContent only)
  const i18n = {
    en: {
      page_title: "NextOS — Prism Glass Updates",
      nav_telemetry: "Telemetry",
      nav_channels: "Channels",
      nav_integrity: "Integrity",
      nav_history: "History",
      nav_access: "Beta & Studio",
      nav_faq: "FAQ",
      hero_title_a: "Updates built for",
      hero_title_b: "clarity & trust.",
      hero_lead: "NextOS delivers verified Android system packages with PAT-free public downloads, SHA-256 checksum validation, live staged rollout waves, 30% battery safety gating, offline history, and full English, Urdu (RTL), and Chinese interfaces.",
      hero_dl_btn: "Download APK / Bundle",
      hero_compare_btn: "Compare Channels",
      jump_label: "Jump to:",
      locale_tagline: "Calm, verified Android updates ready for everyday devices.",
      hero_card_sub: "Prism Glass Release Engine",
      mascot_caption: "Voxel Guardian checks every download before install — zero tracking, zero exposed secrets.",
      telemetry_eyebrow: "Release Telemetry",
      telemetry_title: "Verified downloads & estimated adoption",
      refresh_btn: "Refresh Live Data",
      metric_tag: "Latest Tag",
      metric_date: "Published Date",
      metric_size: "Asset Size",
      metric_downloads: "Verified Download Totals",
      integrity_box_title: "Integrity & Rollout Estimate",
      strict_gate_badge: "Strict Gate",
      sha_label: "SHA-256 Checksum",
      copy_btn: "Copy",
      adoption_label: "Estimated Rollout / Adoption",
      notes_title: "Release Notes",
      all_versions_link: "All versions",
      assets_title: "Downloadable Assets",
      assets_sub: "Per-asset verified download count, size, and SHA-256 checksum status.",
      pat_free_badge: "PAT-Free Public Reads",
      channels_eyebrow: "Channel Comparison",
      channels_title: "Choose how fast you receive updates",
      channels_sub: "Switch tracks below to inspect eligibility, staged rollout waves, and Closed Beta access stages.",
      ch_stable: "Stable",
      ch_early: "Early Access",
      ch_beta: "Closed Beta",
      table_title: "Side-by-Side Overview",
      th_feature: "Feature",
      td_access: "Access",
      td_public: "Public",
      td_optin: "Menu Opt-in",
      td_gated: "Open CB / Gated",
      td_pat: "PAT Required",
      td_no: "No",
      td_no_public: "No (public read)",
      td_sha: "SHA-256 Gate",
      td_enforced: "Enforced",
      td_battery: "Battery Check",
      td_waves: "Rollout Waves",
      td_full_staged: "Full / Staged",
      td_preview_wave: "Preview wave",
      td_tester_wave: "Tester wave",
      safety_eyebrow: "Safety & Integrity Guide",
      safety_title: "Four gates protect every update",
      safety_sub: "Every package is checked automatically before flashing so corrupted or unsafe downloads are stopped early.",
      gate1_title: "1. SHA-256 Digest",
      gate1_desc: "Matches the package hash against published release metadata and blocks mismatches before export or install.",
      gate2_title: "2. 30% Battery Floor",
      gate2_desc: "Blocks risky install prompts when charge drops below 30% to prevent power loss during partition updates.",
      gate3_title: "3. Offline History",
      gate3_desc: "Locally cached release records stay readable offline or during API rate limits without losing past milestones.",
      gate4_title: "4. Zero-Leak Separation",
      gate4_desc: "Public downloads need zero tokens. Admin writes and diagnostics stay strictly locked behind build-provisioned authentication.",
      history_eyebrow: "Offline History Preview",
      history_title: "Recent milestones & snapshots",
      history_sub: "Populated automatically from public GitHub Releases with a safe local fallback when offline.",
      gallery_eyebrow: "UI Showcase Gallery",
      gallery_title: "Crafted Prism Glass surfaces",
      gallery_sub: "High-contrast light and dark modes with localized Space Grotesk, Inter, Noto Nastaliq Urdu, and Noto Sans SC typography.",
      gal1_title: "System Update Hub",
      gal1_desc: "Clear status hierarchy, live staged wave progress, and instant language switching.",
      gal2_title: "Channel Lifecycle",
      gal2_desc: "Stable by default, optional Early Access, and Open or Gated Closed Beta control.",
      gal3_title: "History & Safety",
      gal3_desc: "Offline-ready timeline paired with SHA-256 verification and 30% battery safety.",
      handbook_title: "Four-Block Safety Handbook",
      hb1_title: "Status & Active Track",
      hb1_desc: "Stable is active by default with zero login required. Switch to Early Access or Closed Beta whenever published.",
      hb2_title: "Device & Region Match",
      hb2_desc: "Confirm device alias and region settings, plus live staged rollout batch percentages and next-wave schedule ETAs.",
      hb3_title: "30% Battery & SHA-256",
      hb3_desc: "One unified safety panel enforces charge level >= 30%, HTTPS-only redirects, and strict 64-character SHA-256 verification.",
      hb4_title: "Downloads & History",
      hb4_desc: "Pause, resume, verify local ZIPs, inspect release notes, and browse offline cached history even when rate-limited.",
      access_eyebrow: "Server-Proxied Gateway",
      access_title: "Closed Beta & Developer Studio",
      access_sub: "Public OTA telemetry above is strictly read-only. Closed Beta applications and Developer Mode writes verify through your Cloudflare Worker proxy so zero secrets or passcodes exist in browser code.",
      proxy_title: "Proxy Endpoint Settings (Non-Secret)",
      proxy_sub: "Optional public Cloudflare Worker URL and Cloudflare Turnstile Site Key. Secret keys stay strictly in Worker / GitHub Repository Secrets.",
      disconnect_btn: "Disconnect Proxy",
      proxy_origin_label: "Worker Proxy Origin (HTTPS)",
      turnstile_label: "Cloudflare Turnstile Site Key (Public)",
      connect_proxy_btn: "Connect Proxy & Load Bot Check",
      beta_title: "Closed Beta Application",
      beta_sub: "Input-validated, rate-limited, and bot-protected before reaching server workflow dispatch.",
      beta_device_label: "Device Codename *",
      beta_region_label: "Region Code *",
      beta_build_label: "Current Build",
      beta_handle_label: "Tester Handle *",
      beta_email_label: "Optional Email (or use Tester Handle above)",
      beta_note_label: "Testing Notes (Optional)",
      beta_consent: "I understand Closed Beta builds are pre-release and verified by SHA-256 before flashing.",
      beta_submit_btn: "Submit Closed Beta Request",
      dev_title: "Developer Mode (Server Auth)",
      dev_sub: "Passcode is hashed and verified strictly inside Cloudflare Worker Secrets. Session lives in memory only.",
      dev_passcode_label: "Private Developer Passcode",
      dev_login_btn: "Verify via Worker Proxy",
      dev_lock_btn: "Lock Session",
      faq_eyebrow: "FAQ",
      faq_title: "Common questions",
      faq_sub: "Quick answers on privacy, downloads, channels, and verification.",
      faq1_q: "Do I need a token or login to check and download updates?",
      faq1_a: "No. Public update checks and package downloads are completely PAT-free. Tokens are restricted strictly to authenticated maintainer write operations inside the locked Developer Studio.",
      faq2_q: "What is the difference between Verified Download Totals and Estimated Adoption?",
      faq2_a: "Verified Download Totals are exact cumulative counts summed from public GitHub Releases assets. Estimated Rollout / Adoption is explicitly labeled as an estimate — NextOS never collects live active-user telemetry.",
      faq3_q: "How does the 30% battery check and SHA-256 gate keep my phone safe?",
      faq3_a: "Before installing, the app checks that battery charge is at least 30%, enforces HTTPS-only redirects, and verifies every package with a matching SHA-256 digest.",
      faq4_q: "Which languages and display directions are supported?",
      faq4_a: "Both the Android app and this release portal support English, Urdu (full right-to-left layout), and Simplified Chinese, plus monospace formatting for checksums.",
      footer_brand: "Prism Glass verified release portal",
      footer_meta: "Static GitHub Pages · Zero secrets · Zero tracking",
    },
    ur: {
      page_title: "NextOS — پرزم گلاس اپ ڈیٹس",
      nav_telemetry: "اعداد و شمار",
      nav_channels: "چینلز",
      nav_integrity: "تحفظ",
      nav_history: "تاریخچہ",
      nav_access: "بیٹا اور اسٹوڈیو",
      nav_faq: "سوالات",
      hero_title_a: "ایسی اپ ڈیٹس جن میں ہو",
      hero_title_b: "وضاحت اور بھروسہ۔",
      hero_lead: "NextOS تصدیق شدہ اینڈرائیڈ سسٹم پیکجز فراہم کرتا ہے جن میں بغیر ٹوکن پبلک ڈاؤن لوڈز، SHA-256 تصدیق، لائیو مرحلہ وار بیچ معلومات، 30% بیٹری حفاظتی گیٹ، آف لائن تاریخچہ، اور مکمل انگریزی، اردو (RTL)، اور چینی زبان کی سہولت شامل ہے۔",
      hero_dl_btn: "APK / بنڈل ڈاؤن لوڈ کریں",
      hero_compare_btn: "چینلز کا موازنہ",
      jump_label: "فوری جائیں:",
      locale_tagline: "روزمرہ ڈیوائسز کے لیے پرسکون اور تصدیق شدہ اینڈرائیڈ اپ ڈیٹس۔",
      hero_card_sub: "پرزم گلاس ریلیز انجن",
      mascot_caption: "ووکسل گارڈین ہر ڈاؤن لوڈ کی انسٹال سے پہلے تصدیق کرتا ہے — صفر ٹریکنگ، صفر خفیہ ڈیٹا۔",
      telemetry_eyebrow: "ریلیز ٹیلی میٹری",
      telemetry_title: "تصدیق شدہ ڈاؤن لوڈز اور متوقع استعمال",
      refresh_btn: "لائیو ڈیٹا تازہ کریں",
      metric_tag: "تازہ ترین ورژن",
      metric_date: "تاریخ اشاعت",
      metric_size: "فائل سائز",
      metric_downloads: "کل تصدیق شدہ ڈاؤن لوڈز",
      integrity_box_title: "سالمیت اور رول آؤٹ کا اندازہ",
      strict_gate_badge: "سخت حفاظتی گیٹ",
      sha_label: "SHA-256 چیک سم",
      copy_btn: "کاپی کریں",
      adoption_label: "متوقع رول آؤٹ / استعمال",
      notes_title: "ریلیز نوٹس",
      all_versions_link: "تمام ورژنز",
      assets_title: "ڈاؤن لوڈ کے قابل فائلیں",
      assets_sub: "ہر فائل کے تصدیق شدہ ڈاؤن لوڈز، سائز اور SHA-256 کی صورتحال۔",
      pat_free_badge: "بغیر ٹوکن پبلک رسائی",
      channels_eyebrow: "چینل موازنہ",
      channels_title: "اپنی رفتار سے اپ ڈیٹس منتخب کریں",
      channels_sub: "اہلیت، مرحلہ وار بیچز اور کلوزڈ بیٹا رسائی دیکھنے کے لیے چینل بدلیں۔",
      ch_stable: "اسٹیبل",
      ch_early: "ارلی ایکسیس",
      ch_beta: "کلوزڈ بیٹا",
      table_title: "مختصر موازنہ",
      th_feature: "خصوصیت",
      td_access: "رسائی",
      td_public: "عوامی",
      td_optin: "مینو سے انتخاب",
      td_gated: "اوپن یا درخواست کے ساتھ",
      td_pat: "ٹوکن کی ضرورت",
      td_no: "نہیں",
      td_no_public: "نہیں (عوامی مطالعہ)",
      td_sha: "SHA-256 تصدیق",
      td_enforced: "لازمی",
      td_battery: "بیٹری چیک",
      td_waves: "رول آؤٹ مراحل",
      td_full_staged: "مکمل / مرحلہ وار",
      td_preview_wave: "پری ویو بیچ",
      td_tester_wave: "ٹیسٹر بیچ",
      safety_eyebrow: "حفاظتی رہنما",
      safety_title: "چار حفاظتی گیٹس ہر اپ ڈیٹ کو محفوظ رکھتے ہیں",
      safety_sub: "ہر پیکج انسٹال سے پہلے خودکار جانچ سے گزرتا ہے تاکہ خراب یا غیر محفوظ فائلیں روکی جا سکیں۔",
      gate1_title: "1. SHA-256 تصدیق",
      gate1_desc: "پیکج کے ہیش کا شائع شدہ میٹا ڈیٹا سے موازنہ کرتا ہے اور غلطی کی صورت میں انسٹال روک دیتا ہے۔",
      gate2_title: "2. 30% بیٹری حد",
      gate2_desc: "بیٹری 30% سے کم ہونے پر انسٹال پرامپٹ روک دیتا ہے تاکہ اپ ڈیٹ کے دوران فون بند نہ ہو۔",
      gate3_title: "3. آف لائن تاریخچہ",
      gate3_desc: "انٹرنیٹ نہ ہونے یا API کی حد پوری ہونے پر بھی محفوظ شدہ ریلیز ریکارڈ نظر آتے ہیں۔",
      gate4_title: "4. صفر راز علیحدگی",
      gate4_desc: "عوامی ڈاؤن لوڈز کے لیے کسی ٹوکن کی ضرورت نہیں۔ ایڈمن کارروائیاں محفوظ تصدیق کے پیچھے بند رہتی ہیں۔",
      history_eyebrow: "آف لائن تاریخچہ",
      history_title: "حالیہ ریلیز سنگِ میل",
      history_sub: "عوامی GitHub Releases سے خودکار لوڈ ہوتا ہے اور آف لائن ہونے پر محفوظ کاپی دکھاتا ہے۔",
      gallery_eyebrow: "یو آئی جھلک",
      gallery_title: "پرزم گلاس انٹرفیس",
      gallery_sub: "ڈارک اور لائٹ تھیمز کے ساتھ اردو، انگریزی اور چینی فونٹس کی خوبصورت ترتیب۔",
      gal1_title: "سسٹم اپ ڈیٹ حب",
      gal1_desc: "واضح صورتحال، لائیو مرحلہ وار بیچ پیش رفت، اور فوری زبان تبدیلی۔",
      gal2_title: "چینل لائف سائیکل",
      gal2_desc: "پہلے سے اسٹیبل، اختیاری ارلی ایکسیس، اور کنٹرولڈ کلوزڈ بیٹا۔",
      gal3_title: "تاریخچہ اور تحفظ",
      gal3_desc: "آف لائن ٹائم لائن، SHA-256 تصدیق اور 30% بیٹری تحفظ۔",
      handbook_title: "چار حصوں کی حفاظتی گائیڈ",
      hb1_title: "صورتحال اور فعال چینل",
      hb1_desc: "اسٹیبل چینل بغیر لاگ ان پہلے سے فعال ہوتا ہے۔ دستیاب ہونے پر ارلی ایکسیس یا بیٹا میں منتقل ہوں۔",
      hb2_title: "ڈیوائس اور علاقہ مطابقت",
      hb2_desc: "ڈیوائس کوڈ، علاقہ، لائیو رول آؤٹ بیچ فیصد اور اگلے بیچ کا متوقع وقت دیکھیں۔",
      hb3_title: "30% بیٹری اور SHA-256",
      hb3_desc: "یکساں حفاظتی پینل 30% بیٹری، صرف HTTPS روابط اور مکمل SHA-256 چیک کو لازمی بناتا ہے۔",
      hb4_title: "ڈاؤن لوڈز اور تاریخچہ",
      hb4_desc: "فائل روکیں، دوبارہ شروع کریں، مقامی ZIP کی تصدیق کریں اور آف لائن تاریخچہ دیکھیں۔",
      access_eyebrow: "سرور پراکسی گیٹ وے",
      access_title: "کلوزڈ بیٹا اور ڈویلپر اسٹوڈیو",
      access_sub: "اوپر دی گئی عوامی معلومات صرف مطالعے کے لیے ہیں۔ بیٹا درخواستیں اور ڈویلپر تصدیق آپ کی Cloudflare Worker پراکسی سے گزرتی ہے۔",
      proxy_title: "پراکسی سیٹنگز (غیر خفیہ)",
      proxy_sub: "اختیاری Worker URL اور Turnstile Site Key۔ تمام خفیہ چابیاں صرف سرور سیکرٹس میں رہتی ہیں۔",
      disconnect_btn: "پراکسی منقطع کریں",
      proxy_origin_label: "Worker پراکسی URL (HTTPS)",
      turnstile_label: "Cloudflare Turnstile سائٹ کی",
      connect_proxy_btn: "پراکسی جوڑیں اور چیک لوڈ کریں",
      beta_title: "کلوزڈ بیٹا درخواست",
      beta_sub: "سرور پر بھیجنے سے پہلے ان پٹ چیک، ریٹ لیمٹ اور بوٹ تحفظ لاگو ہوتا ہے۔",
      beta_device_label: "ڈیوائس کوڈ *",
      beta_region_label: "علاقہ کوڈ *",
      beta_build_label: "موجودہ بلڈ",
      beta_handle_label: "ٹیسٹر ہینڈل *",
      beta_email_label: "اختیاری ای میل (یا اوپر ہینڈل لکھیں)",
      beta_note_label: "ٹیسٹنگ نوٹس (اختیاری)",
      beta_consent: "میں سمجھتا ہوں کہ کلوزڈ بیٹا پری ریلیز بلڈز ہیں اور انسٹال سے پہلے SHA-256 تصدیق ہوتی ہے۔",
      beta_submit_btn: "کلوزڈ بیٹا درخواست جمع کریں",
      dev_title: "ڈویلپر موڈ (سرور تصدیق)",
      dev_sub: "پاس کوڈ صرف سرور سیکرٹس میں تصدیق ہوتا ہے۔ سیشن صرف میموری میں رہتا ہے۔",
      dev_passcode_label: "نجی ڈویلپر پاس کوڈ",
      dev_login_btn: "پراکسی کے ذریعے تصدیق",
      dev_lock_btn: "سیشن لاک کریں",
      faq_eyebrow: "عام سوالات",
      faq_title: "اکثر پوچھے جانے والے سوالات",
      faq_sub: "رازداری، ڈاؤن لوڈز، چینلز اور تصدیق کے بارے میں مختصر جوابات۔",
      faq1_q: "کیا اپ ڈیٹس چیک اور ڈاؤن لوڈ کرنے کے لیے ٹوکن یا لاگ ان ضروری ہے؟",
      faq1_a: "نہیں۔ تمام عوامی اپ ڈیٹ چیکس اور ڈاؤن لوڈز مکمل طور پر بغیر ٹوکن ہیں۔",
      faq2_q: "تصدیق شدہ ڈاؤن لوڈز اور متوقع استعمال میں کیا فرق ہے؟",
      faq2_a: "تصدیق شدہ ڈاؤن لوڈز عوامی GitHub Releases کی اصل گنتی ہیں، جبکہ رول آؤٹ فیصد صرف تخمینہ ہے۔ صارفین کی لائیو ٹریکنگ نہیں کی جاتی۔",
      faq3_q: "30% بیٹری اور SHA-256 چیک فون کو کیسے محفوظ رکھتے ہیں؟",
      faq3_a: "انسٹال سے پہلے ایپ کم از کم 30% بیٹری، صرف HTTPS روابط اور مکمل SHA-256 ہیش کی تصدیق کرتی ہے۔",
      faq4_q: "کون سی زبانیں دستیاب ہیں؟",
      faq4_a: "اینڈرائیڈ ایپ اور یہ ویب پورٹل دونوں انگریزی، اردو (مکمل RTL لے آؤٹ) اور چینی زبان کی حمایت کرتے ہیں۔",
      footer_brand: "پرزم گلاس تصدیق شدہ ریلیز پورٹل",
      footer_meta: "اسٹیٹک GitHub Pages · صفر خفیہ ڈیٹا · صفر ٹریکنگ",
    },
    zh: {
      page_title: "NextOS — 棱镜玻璃系统更新",
      nav_telemetry: "统计数据",
      nav_channels: "更新通道",
      nav_integrity: "安全校验",
      nav_history: "历史记录",
      nav_access: "内测与工作室",
      nav_faq: "常见问题",
      hero_title_a: "专为清晰与信任打造的",
      hero_title_b: "系统更新体验。",
      hero_lead: "NextOS 提供经过验证的 Android 系统包，支持免 Token 公开下载、SHA-256 校验、实时分批推送进度、30% 电量安全保护、离线更新历史，以及完整的英文、乌尔都语（RTL）和中文界面。",
      hero_dl_btn: "下载 APK / 更新包",
      hero_compare_btn: "对比更新通道",
      jump_label: "快速跳转：",
      locale_tagline: "为日常设备打造的安静、可验证的 Android 系统更新体验。",
      hero_card_sub: "棱镜玻璃发布引擎",
      mascot_caption: "方块守卫在每次安装前校验下载完整性 — 零追踪、零密钥泄露。",
      telemetry_eyebrow: "发布统计",
      telemetry_title: "已验证下载量与预估覆盖率",
      refresh_btn: "刷新实时数据",
      metric_tag: "最新标签",
      metric_date: "发布日期",
      metric_size: "文件大小",
      metric_downloads: "已验证总下载量",
      integrity_box_title: "完整性与推送预估",
      strict_gate_badge: "严格校验",
      sha_label: "SHA-256 校验值",
      copy_btn: "复制",
      adoption_label: "预估推送 / 覆盖率",
      notes_title: "更新说明",
      all_versions_link: "全部版本",
      assets_title: "可下载文件",
      assets_sub: "每个安装包显示已验证下载次数、文件大小及 SHA-256 状态。",
      pat_free_badge: "免 Token 公开读取",
      channels_eyebrow: "通道对比",
      channels_title: "选择适合你的更新节奏",
      channels_sub: "切换下方通道以查看参与资格、分批推送波次及内测阶段。",
      ch_stable: "正式版",
      ch_early: "抢先体验",
      ch_beta: "封闭内测",
      table_title: "对比总览",
      th_feature: "特性",
      td_access: "获取方式",
      td_public: "公开",
      td_optin: "菜单切换",
      td_gated: "开放内测 / 审批",
      td_pat: "需要 Token",
      td_no: "不需要",
      td_no_public: "不需要（公开读取）",
      td_sha: "SHA-256 校验",
      td_enforced: "强制执行",
      td_battery: "电量检查",
      td_waves: "推送方式",
      td_full_staged: "全量 / 分批",
      td_preview_wave: "预览波次",
      td_tester_wave: "测试波次",
      safety_eyebrow: "安全与完整性指南",
      safety_title: "四重安全防线保护每次更新",
      safety_sub: "每个更新包在安装前均自动校验，提前拦截损坏或不安全的下载。",
      gate1_title: "1. SHA-256 摘要校验",
      gate1_desc: "将安装包哈希与官方发布元数据比对，不匹配时立即拦截导出或安装。",
      gate2_title: "2. 30% 电量下限",
      gate2_desc: "当电量低于 30% 时阻止安装提示，防止刷写分区期间意外断电。",
      gate3_title: "3. 离线历史记录",
      gate3_desc: "本地缓存的发布记录在离线或接口限流时仍可随时浏览。",
      gate4_title: "4. 零泄露权限隔离",
      gate4_desc: "公开下载无需任何密钥。管理写入与诊断功能严格锁定在安全认证之后。",
      history_eyebrow: "离线历史预览",
      history_title: "近期版本里程碑",
      history_sub: "自动从公开 GitHub Releases 拉取，离线时平滑回退至本地快照。",
      gallery_eyebrow: "界面展示",
      gallery_title: "精致的棱镜玻璃界面",
      gallery_sub: "高对比度深浅色主题，搭配 Space Grotesk、Inter、Noto Nastaliq Urdu 与 Noto Sans SC 字体。",
      gal1_title: "系统更新中心",
      gal1_desc: "清晰的状态层级、实时分批推送进度与即时语言切换。",
      gal2_title: "通道生命周期",
      gal2_desc: "默认正式版，按需开启抢先体验或封闭内测。",
      gal3_title: "历史与安全",
      gal3_desc: "离线时间轴结合 SHA-256 校验与 30% 电量保护。",
      handbook_title: "四模块安全手册",
      hb1_title: "状态与当前通道",
      hb1_desc: "正式版默认启用，无需登录即可检查和下载更新。",
      hb2_title: "设备与地区匹配",
      hb2_desc: "核对设备代号与地区设置，并实时查看当前分批推送比例与下一波时间。",
      hb3_title: "30% 电量与 SHA-256",
      hb3_desc: "统一安全面板强制校验电量 >= 30%、仅 HTTPS 重定向及完整 SHA-256。",
      hb4_title: "下载管理与历史",
      hb4_desc: "支持暂停、断点续传、校验本地 ZIP 以及离线查阅更新说明。",
      access_eyebrow: "服务端代理网关",
      access_title: "封闭内测与开发者工作室",
      access_sub: "上方公开数据严格只读。内测申请与开发者验证通过 Cloudflare Worker 代理执行，浏览器中绝不包含任何密钥。",
      proxy_title: "代理端点设置（无密钥）",
      proxy_sub: "可选填入公开 Worker URL 与 Turnstile Site Key。密钥严格保存在服务端。",
      disconnect_btn: "断开代理",
      proxy_origin_label: "Worker 代理地址 (HTTPS)",
      turnstile_label: "Cloudflare Turnstile 站点密钥",
      connect_proxy_btn: "连接代理并加载验证",
      beta_title: "封闭内测申请",
      beta_sub: "提交前经过严格格式校验、限流与人机验证保护。",
      beta_device_label: "设备代号 *",
      beta_region_label: "地区代码 *",
      beta_build_label: "当前版本号",
      beta_handle_label: "测试者标识 *",
      beta_email_label: "可选邮箱（或使用上方测试者标识）",
      beta_note_label: "测试备注（可选）",
      beta_consent: "我了解封闭内测属于预发布版本，安装前会经过 SHA-256 校验。",
      beta_submit_btn: "提交内测申请",
      dev_title: "开发者模式（服务端验证）",
      dev_sub: "口令仅在 Cloudflare Worker Secrets 中校验，会话仅存于内存。",
      dev_passcode_label: "私有开发者口令",
      dev_login_btn: "通过代理验证",
      dev_lock_btn: "锁定会话",
      faq_eyebrow: "常见问题",
      faq_title: "快速解答",
      faq_sub: "关于隐私、下载、更新通道与安全校验的常见疑问。",
      faq1_q: "检查和下载更新需要 Token 或登录吗？",
      faq1_a: "不需要。公开更新检查与下载完全免 Token。",
      faq2_q: "已验证下载量与预估覆盖率有什么区别？",
      faq2_a: "已验证下载量直接统计自 GitHub Releases；覆盖率仅为估算值，NextOS 绝不收集活跃用户隐私。",
      faq3_q: "30% 电量检查与 SHA-256 如何保护手机？",
      faq3_a: "安装前应用会强制核验电量不低于 30%、仅允许 HTTPS 链接并校验完整 SHA-256 摘要。",
      faq4_q: "支持哪些语言和排版方向？",
      faq4_a: "Android 应用与本门户均完整支持英文、乌尔都语（全页 RTL）和简体中文。",
      footer_brand: "棱镜玻璃已验证发布门户",
      footer_meta: "静态 GitHub Pages · 零密钥 · 零追踪",
    },
  };

  let activeLang = "en";
  const localeBtns = document.querySelectorAll(".locale-btn");
  const navLangSelect = document.getElementById("navLangSelect");
  const localeTagline = document.getElementById("localeTagline");

  // Interactive Channel Comparison tabs (localized per active language)
  const channelData = {
    en: {
      stable: {
        badge: "Default Track",
        badgeClass: "badge badge-emerald",
        title: "Stable Channel",
        desc: "Recommended for everyday phones. Verified public releases with automatic SHA-256 checksum checks and 30% battery safety gating.",
        items: [
          "No sign-up, token, or application required",
          "HTTPS delivery with strict SHA-256 digest gate",
          "Live staged batch percentage & next wave schedule",
          "Offline release history preserved automatically",
        ],
      },
      early: {
        badge: "Opt-In Preview",
        badgeClass: "badge badge-cyan",
        title: "Early Access Channel",
        desc: "Try upcoming verified features ahead of broad rollout. Unlocks right from the overflow menu when published for your device and region.",
        items: [
          "Direct one-tap opt-in from the User Portal menu",
          "Zero application form required to participate",
          "Identical SHA-256 and 30% battery protection",
          "Switch back to Stable anytime in one tap",
        ],
      },
      beta: {
        badge: "Open CB or Gated",
        badgeClass: "badge badge-indigo",
        title: "Closed Beta Channel",
        desc: "Flexible preview track supporting both Open CB (direct tester access) and Application-Gated rounds managed by maintainers.",
        items: [
          "Configurable in-app Beta application form",
          "Clear 4-stage lifecycle: Pending, Approved, Rejected, Revoked",
          "Public reads remain PAT-free even for gated rounds",
          "Maintainer reviews stay strictly inside locked Developer Mode",
        ],
      },
    },
    ur: {
      stable: {
        badge: "بنیادی چینل",
        badgeClass: "badge badge-emerald",
        title: "اسٹیبل چینل",
        desc: "روزمرہ فونز کے لیے بہترین۔ خودکار SHA-256 تصدیق اور 30% بیٹری حفاظتی گیٹ کے ساتھ تصدیق شدہ عوامی ریلیزز۔",
        items: [
          "کسی لاگ ان، ٹوکن یا درخواست کی ضرورت نہیں",
          "سخت SHA-256 تصدیق کے ساتھ HTTPS ڈاؤن لوڈ",
          "لائیو مرحلہ وار بیچ فیصد اور اگلے بیچ کا وقت",
          "آف لائن ریلیز تاریخچہ خودکار محفوظ رہتا ہے",
        ],
      },
      early: {
        badge: "پری ویو چینل",
        badgeClass: "badge badge-cyan",
        title: "ارلی ایکسیس چینل",
        desc: "وسیع رول آؤٹ سے پہلے نئی تصدیق شدہ خصوصیات آزمائیں۔ دستیاب ہونے پر مینو سے ایک کلک میں شامل ہوں۔",
        items: [
          "یوزر پورٹل مینو سے فوری شمولیت",
          "کوئی درخواست فارم درکار نہیں",
          "وہی SHA-256 اور 30% بیٹری تحفظ",
          "کسی بھی وقت اسٹیبل پر واپس جائیں",
        ],
      },
      beta: {
        badge: "اوپن یا محدود",
        badgeClass: "badge badge-indigo",
        title: "کلوزڈ بیٹا چینل",
        desc: "لچکدار پری ویو ٹریک جو اوپن اور درخواست پر مبنی دونوں مراحل کی حمایت کرتا ہے۔",
        items: [
          "ایپ میں قابلِ ترتیب بیٹا درخواست فارم",
          "واضح 4 مراحل: زیرِ التوا، منظور، مسترد، منسوخ",
          "عوامی مطالعہ ہمیشہ بغیر ٹوکن رہتا ہے",
          "جائزے صرف لاک شدہ ڈویلپر موڈ میں ہوتے ہیں",
        ],
      },
    },
    zh: {
      stable: {
        badge: "默认通道",
        badgeClass: "badge badge-emerald",
        title: "正式版通道",
        desc: "适合日常主力机使用。默认启用自动 SHA-256 校验与 30% 电量安全门禁。",
        items: [
          "无需注册、Token 或提交申请",
          "仅通过 HTTPS 分发并强制校验 SHA-256",
          "实时显示分批推送比例与下一波计划时间",
          "自动保留离线更新历史记录",
        ],
      },
      early: {
        badge: "自选预览",
        badgeClass: "badge badge-cyan",
        title: "抢先体验通道",
        desc: "在全面推送前抢先体验已验证的新功能，发布后可从菜单一键加入。",
        items: [
          "在用户门户菜单中一键切换",
          "无需填写任何申请表单",
          "享有相同的 SHA-256 与 30% 电量保护",
          "可随时一键切回正式版",
        ],
      },
      beta: {
        badge: "开放或审批",
        badgeClass: "badge badge-indigo",
        title: "封闭内测通道",
        desc: "同时支持开放内测（直接加入）与审批制内测轮次。",
        items: [
          "内置可配置的内测申请表单",
          "清晰四状态：待审核、已通过、已拒绝、已撤销",
          "公开读取始终免 Token",
          "审核操作仅限受保护的开发者模式",
        ],
      },
    },
  };

  let activeChannel = "stable";
  const channelTabs = document.querySelectorAll(".channel-tab");
  const channelPanel = document.getElementById("channelDetailPanel");
  const channelChecklist = document.getElementById("channelChecklist");

  function renderChannel(key) {
    activeChannel = key;
    const langPack = channelData[activeLang] || channelData.en;
    const info = langPack[key] || langPack.stable;
    const badgeEl = document.getElementById("channelBadge");
    if (badgeEl) {
      badgeEl.className = info.badgeClass;
      badgeEl.textContent = info.badge;
    }
    setText("channelTitle", info.title);
    setText("channelDesc", info.desc);
    if (channelPanel) {
      channelPanel.setAttribute("aria-labelledby", "tab-" + key);
    }
    if (channelChecklist) {
      clearNode(channelChecklist);
      info.items.forEach(function (itemText) {
        const li = makeEl("li");
        li.appendChild(makeEl("span", "check-icon", "\u2713"));
        li.appendChild(makeEl("span", "", itemText));
        channelChecklist.appendChild(li);
      });
    }
  }

  function applyLanguage(lang) {
    const valid = i18n[lang] ? lang : "en";
    activeLang = valid;
    const dict = i18n[valid];

    root.setAttribute("lang", valid);
    root.setAttribute("dir", valid === "ur" ? "rtl" : "ltr");
    if (dict.page_title) document.title = dict.page_title;

    document.querySelectorAll("[data-i18n]").forEach(function (el) {
      const key = el.getAttribute("data-i18n");
      if (key && Object.prototype.hasOwnProperty.call(dict, key)) {
        el.textContent = dict[key];
      }
    });

    localeBtns.forEach(function (btn) {
      btn.setAttribute("aria-pressed", String(btn.getAttribute("data-lang") === valid));
    });
    if (navLangSelect) navLangSelect.value = valid;
    if (localeTagline) localeTagline.setAttribute("data-locale", valid);

    renderChannel(activeChannel);

    try {
      window.localStorage.setItem(langStorageKey, valid);
    } catch (_) {
      // Ignore storage access errors.
    }
  }

  localeBtns.forEach(function (btn) {
    btn.addEventListener("click", function () {
      applyLanguage(btn.getAttribute("data-lang") || "en");
    });
  });
  if (navLangSelect) {
    navLangSelect.addEventListener("change", function () {
      applyLanguage(navLangSelect.value || "en");
    });
  }

  let initialLang = "en";
  try {
    const savedLang = window.localStorage.getItem(langStorageKey);
    if (savedLang && i18n[savedLang]) initialLang = savedLang;
  } catch (_) {
    // Ignore storage access errors.
  }
  applyLanguage(initialLang);

  channelTabs.forEach(function (tab) {
    tab.addEventListener("click", function () {
      const key = tab.getAttribute("data-channel") || "stable";
      channelTabs.forEach(function (t) {
        t.setAttribute("aria-selected", String(t === tab));
      });
      renderChannel(key);
    });
  });

  // Interactive FAQ accordion
  const faqTriggers = document.querySelectorAll(".faq-trigger");
  faqTriggers.forEach(function (trigger) {
    trigger.addEventListener("click", function () {
      const expanded = trigger.getAttribute("aria-expanded") === "true";
      const targetId = trigger.getAttribute("aria-controls");
      const panel = targetId ? document.getElementById(targetId) : null;
      trigger.setAttribute("aria-expanded", String(!expanded));
      if (panel) {
        panel.setAttribute("data-open", String(!expanded));
      }
    });
  });

  // Live pointer/touch-reactive lighting
  if (!prefersReducedMotion && pointerGlow) {
    let rafId = null;
    let targetX = window.innerWidth * 0.5;
    let targetY = window.innerHeight * 0.22;

    window.addEventListener(
      "pointermove",
      function (event) {
        targetX = event.clientX;
        targetY = event.clientY;
        if (rafId !== null) return;
        rafId = window.requestAnimationFrame(function () {
          pointerGlow.style.setProperty("--gx", targetX + "px");
          pointerGlow.style.setProperty("--gy", targetY + "px");
          rafId = null;
        });
      },
      { passive: true }
    );

    const cards = document.querySelectorAll(".interactive-glass");
    cards.forEach(function (card) {
      card.addEventListener(
        "pointermove",
        function (event) {
          const rect = card.getBoundingClientRect();
          card.style.setProperty("--lx", event.clientX - rect.left + "px");
          card.style.setProperty("--ly", event.clientY - rect.top + "px");
        },
        { passive: true }
      );
    });
  }

  // Smooth scroll reveals
  const revealEls = document.querySelectorAll(".reveal");
  if (prefersReducedMotion || !("IntersectionObserver" in window)) {
    revealEls.forEach(function (el) {
      el.classList.add("is-visible");
    });
  } else {
    const observer = new IntersectionObserver(
      function (entries) {
        entries.forEach(function (entry) {
          if (entry.isIntersecting) {
            entry.target.classList.add("is-visible");
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.08 }
    );
    revealEls.forEach(function (el) {
      observer.observe(el);
    });
  }

  // Release Telemetry Rendering
  let currentShaValue = "";

  function renderReleasePortal(payload) {
    const latest = payload.latest || {};
    const assets = Array.isArray(latest.assets) ? latest.assets : [];
    const primaryAsset = assets.find(function (a) {
      return typeof a.name === "string" && a.name.toLowerCase().endsWith(".apk");
    }) || assets[0] || null;
    const isLive = payload.data_source === "github_releases_live";
    const isCachedStorage = payload.data_source === "browser_cache";

    const tag = latest.tag_name || "1.2.0-canary.3";
    const channel = latest.channel || "Stable";
    const publishedText = formatDate(latest.published_at);
    const totalDownloads = typeof latest.total_downloads === "number" ? latest.total_downloads : null;
    const formattedDownloads = formatCount(totalDownloads);

    const versionBadge = document.getElementById("heroVersionBadge");
    if (versionBadge) {
      clearNode(versionBadge);
      versionBadge.appendChild(makeEl("span", "badge-dot"));
      versionBadge.appendChild(document.createTextNode(tag + " \u00B7 " + channel));
    }

    const sourceBadge = document.getElementById("dataSourceBadge");
    if (sourceBadge) {
      sourceBadge.textContent = isLive
        ? "Verified Live Data"
        : isCachedStorage
          ? "Cached Release Data"
          : "Cached Fallback";
      sourceBadge.className = isLive ? "badge badge-emerald" : "badge badge-amber";
    }

    setText("metaTag", tag);
    setText("metaChannel", channel + " track");
    setText("metaDate", publishedText);
    setText("metaSourceSub", isLive ? "GitHub Releases API" : "Cached fallback snapshot");
    setText("metaSize", primaryAsset ? formatBytes(primaryAsset.size_bytes) : "\u2014");
    setText(
      "metaAssetCount",
      assets.length === 1 ? "1 package listed" : assets.length + " packages listed"
    );

    setText("metaDownloads", formattedDownloads !== null ? formattedDownloads : "Offline");
    setText(
      "metaDownloadsSub",
      isLive
        ? "Verified asset sum (GitHub API)"
        : formattedDownloads !== null
          ? "Cached asset download sum"
          : "Live counts require online API"
    );

    setText(
      "releaseStatusSummary",
      isLive
        ? "Showing verified public release metadata and cumulative asset downloads."
        : "Showing safe cached fallback metadata (offline, local preview, or API rate limit reached)."
    );
    setText(
      "heroMetaNote",
      isLive
        ? "Latest public release: " + tag + " (" + publishedText + ") \u00B7 " + (formattedDownloads || "0") + " verified downloads"
        : "Offline-safe fallback active \u00B7 Live metadata loads automatically on GitHub Pages."
    );

    // Direct Download CTA
    const heroBtn = document.getElementById("heroDownloadBtn");
    const heroLabel = document.getElementById("heroDownloadLabel");
    const directUrl = (primaryAsset && primaryAsset.download_url) || latest.download_url || latest.html_url || "";
    if (heroBtn) {
      if (isSafeHttpsUrl(directUrl)) {
        heroBtn.setAttribute("href", directUrl);
        heroBtn.setAttribute("rel", "noopener noreferrer");
        if (heroLabel) heroLabel.textContent = "Download " + tag;
      } else {
        heroBtn.setAttribute("href", "#telemetry");
        heroBtn.removeAttribute("rel");
        if (heroLabel) heroLabel.textContent = "Download APK / Bundle";
      }
    }

    const viewReleaseLink = document.getElementById("viewReleaseLink");
    if (viewReleaseLink) {
      if (isSafeHttpsUrl(latest.html_url)) {
        viewReleaseLink.setAttribute("href", latest.html_url);
        viewReleaseLink.setAttribute("rel", "noopener noreferrer");
        viewReleaseLink.textContent = "Open Release Page";
      } else {
        viewReleaseLink.setAttribute("href", "#history");
        viewReleaseLink.removeAttribute("rel");
        viewReleaseLink.textContent = "All versions";
      }
    }

    // SHA-256
    currentShaValue =
      (primaryAsset && primaryAsset.sha256) ||
      latest.sha256 ||
      "f6439402ab78d9613b3da41a7b98cf0218ec2b801afa84b530e381a77282e076";
    setText("metaSha256", currentShaValue);

    // Estimated Rollout / Adoption (explicitly separated from verified download totals)
    const adoptionBadge = document.getElementById("adoptionBadge");
    const adoptionFill = document.getElementById("adoptionBarFill");
    const adoptionWrap = document.getElementById("adoptionBarWrap");
    const adoptionNote = document.getElementById("adoptionNote");
    let adoptionPercent = null;
    if (typeof latest.estimated_rollout_percent === "number" && Number.isFinite(latest.estimated_rollout_percent)) {
      adoptionPercent = Math.max(0, Math.min(100, Math.round(latest.estimated_rollout_percent)));
    } else if (isLive && totalDownloads !== null && totalDownloads > 0 && payload.history_total_downloads > 0) {
      adoptionPercent = Math.max(1, Math.min(100, Math.round((totalDownloads / payload.history_total_downloads) * 100)));
    }

    if (adoptionPercent !== null) {
      if (adoptionBadge) {
        adoptionBadge.textContent = (isLive ? "Estimated: " : "Estimated / Cached: ") + adoptionPercent + "%";
        adoptionBadge.className = "badge badge-cyan";
      }
      if (adoptionFill) adoptionFill.style.width = adoptionPercent + "%";
      if (adoptionWrap) adoptionWrap.setAttribute("aria-valuenow", String(adoptionPercent));
      if (adoptionNote) {
        adoptionNote.textContent =
          "Estimated share of cumulative downloads on the latest release vs. recent releases. Active-user telemetry is never collected.";
      }
    } else {
      if (adoptionBadge) {
        adoptionBadge.textContent = isLive ? "Estimated (Pending)" : "Estimated / Cached";
        adoptionBadge.className = "badge badge-amber";
      }
      if (adoptionFill) adoptionFill.style.width = "0%";
      if (adoptionWrap) adoptionWrap.setAttribute("aria-valuenow", "0");
      if (adoptionNote) {
        adoptionNote.textContent =
          latest.estimated_rollout_label ||
          "We distinguish verified download totals (from GitHub Releases API) from estimated adoption. Active-user telemetry is never collected.";
      }
    }

    // Release Notes
    const notesContainer = document.getElementById("releaseNotesContainer");
    if (notesContainer) {
      clearNode(notesContainer);
      const list = makeEl("ul");
      parseNotesLines(latest.release_notes).forEach(function (line) {
        list.appendChild(makeEl("li", "", line));
      });
      notesContainer.appendChild(list);
    }

    // Assets List
    const assetsContainer = document.getElementById("assetsListContainer");
    if (assetsContainer) {
      clearNode(assetsContainer);
      if (assets.length === 0) {
        assetsContainer.appendChild(
          makeEl("p", "small-note", "No downloadable release assets are listed yet.")
        );
      } else {
        assets.forEach(function (asset) {
          const row = makeEl("div", "asset-row");
          const info = makeEl("div");
          info.appendChild(makeEl("div", "asset-name mono", asset.name || "release-asset"));
          const dlText = formatCount(asset.download_count);
          const metaParts = [
            "Size: " + formatBytes(asset.size_bytes),
            "Verified downloads: " + (dlText !== null ? dlText : "Offline / cached"),
          ];
          if (asset.sha256) {
            const shortSha = String(asset.sha256).length > 22
              ? String(asset.sha256).slice(0, 16) + "\u2026"
              : String(asset.sha256);
            metaParts.push("SHA-256: " + shortSha);
          }
          info.appendChild(makeEl("div", "asset-meta mono", metaParts.join("  \u00B7  ")));
          row.appendChild(info);

          if (isSafeHttpsUrl(asset.download_url)) {
            const dlLink = makeEl("a", "btn btn-primary btn-sm", "Download");
            dlLink.setAttribute("href", asset.download_url);
            dlLink.setAttribute("rel", "noopener noreferrer");
            row.appendChild(dlLink);
          } else {
            row.appendChild(makeEl("span", "badge badge-amber", "Fallback Entry"));
          }
          assetsContainer.appendChild(row);
        });
      }
    }

    // Offline Release History
    const historyContainer = document.getElementById("historyListContainer");
    if (historyContainer) {
      clearNode(historyContainer);
      const historyItems = Array.isArray(payload.history) ? payload.history : [];
      if (historyItems.length === 0) {
        historyContainer.appendChild(
          makeEl("p", "small-note", "No release history records are cached yet.")
        );
      } else {
        historyItems.forEach(function (item) {
          const card = makeEl("article", "glass-panel interactive-glass history-item");
          const top = makeEl("div", "history-row");
          const head = makeEl("div", "history-head");
          head.appendChild(makeEl("h3", "mono", item.tag_name || "1.2.0-canary.3"));
          head.appendChild(makeEl("span", channelBadgeClass(item.channel), item.channel || "Stable"));
          if (item.name && item.name !== item.tag_name) {
            head.appendChild(makeEl("span", "history-meta", item.name));
          }
          top.appendChild(head);
          top.appendChild(makeEl("span", "history-meta mono", formatDate(item.published_at)));
          card.appendChild(top);

          const dlCount = formatCount(item.download_count);
          const metaLine = [
            "Size: " + formatBytes(item.size_bytes),
            "Downloads: " + (dlCount !== null ? dlCount : "Offline / cached"),
            "SHA-256: " + (item.sha256 ? String(item.sha256).slice(0, 18) : "Pending"),
          ].join("  \u00B7  ");
          card.appendChild(makeEl("div", "history-meta mono", metaLine));
          card.appendChild(makeEl("p", "small-note", item.summary || "Verified release milestone."));
          historyContainer.appendChild(card);
        });
      }
    }
  }

  // Copy SHA-256
  const copyBtn = document.getElementById("copyShaBtn");
  if (copyBtn) {
    copyBtn.addEventListener("click", function () {
      const value = currentShaValue || "";
      if (!value || !navigator.clipboard || !navigator.clipboard.writeText) {
        copyBtn.textContent = "Select text";
        window.setTimeout(function () {
          copyBtn.textContent = "Copy";
        }, 1800);
        return;
      }
      navigator.clipboard.writeText(value).then(function () {
        copyBtn.textContent = "Copied";
        window.setTimeout(function () {
          copyBtn.textContent = "Copy";
        }, 1800);
      }).catch(function () {
        copyBtn.textContent = "Failed";
        window.setTimeout(function () {
          copyBtn.textContent = "Copy";
        }, 1800);
      });
    });
  }

  // Runtime GitHub Pages owner/repo discovery (zero hardcoded repo URLs).
  function detectPublicRepoFromPagesUrl() {
    const host = (window.location.hostname || "").toLowerCase();
    if (!host.endsWith(".github.io")) return null;
    const owner = host.slice(0, -".github.io".length);
    const segments = (window.location.pathname || "/").split("/").filter(Boolean);
    const repo = segments[0] || "";
    const valid = /^[A-Za-z0-9_.-]+$/;
    if (!owner || !repo || !valid.test(owner) || !valid.test(repo)) return null;
    return { owner: owner, repo: repo };
  }

  let activeLiveController = null;

  function fetchWithTimeout(url, options, timeoutMs, externalSignal) {
    if (!("AbortController" in window)) {
      return fetch(url, options);
    }
    const controller = new AbortController();
    const onExternalAbort = function () {
      controller.abort();
    };
    if (externalSignal) {
      if (externalSignal.aborted) {
        controller.abort();
      } else {
        externalSignal.addEventListener("abort", onExternalAbort, { once: true });
      }
    }
    const timer = window.setTimeout(function () {
      controller.abort();
    }, timeoutMs);
    return fetch(url, Object.assign({}, options, { signal: controller.signal })).finally(function () {
      window.clearTimeout(timer);
      if (externalSignal) {
        externalSignal.removeEventListener("abort", onExternalAbort);
      }
    });
  }

  function mapGitHubReleasesToPayload(releases) {
    const validReleases = releases.filter(function (r) {
      return r && !r.draft;
    });
    if (validReleases.length === 0) return null;

    const latestRaw = validReleases[0];
    const mappedAssets = (Array.isArray(latestRaw.assets) ? latestRaw.assets : []).map(function (a) {
      return {
        name: a.name || "asset",
        size_bytes: typeof a.size === "number" ? a.size : null,
        download_count: typeof a.download_count === "number" ? a.download_count : 0,
        sha256: extractSha256(latestRaw, a),
        download_url: isSafeHttpsUrl(a.browser_download_url) ? a.browser_download_url : "",
      };
    });
    const latestDownloads = mappedAssets.reduce(function (sum, a) {
      return sum + (a.download_count || 0);
    }, 0);

    const history = validReleases.slice(0, 8).map(function (rel) {
      const relAssets = Array.isArray(rel.assets) ? rel.assets : [];
      const firstAsset = relAssets[0] || null;
      const relDownloads = relAssets.reduce(function (sum, a) {
        return sum + (typeof a.download_count === "number" ? a.download_count : 0);
      }, 0);
      const summaryLines = parseNotesLines(rel.body);
      return {
        tag_name: rel.tag_name || "release",
        name: rel.name || rel.tag_name || "Release",
        channel: inferChannel(rel),
        published_at: rel.published_at || "",
        size_bytes: firstAsset && typeof firstAsset.size === "number" ? firstAsset.size : null,
        download_count: relDownloads,
        sha256: extractSha256(rel, firstAsset),
        summary: summaryLines[0] || "Public release published.",
      };
    });

    const historyTotalDownloads = history.reduce(function (sum, h) {
      return sum + (h.download_count || 0);
    }, 0);

    return {
      schema_version: 5,
      app_name: "NextOS",
      data_source: "github_releases_live",
      is_estimated: true,
      history_total_downloads: historyTotalDownloads,
      latest: {
        tag_name: latestRaw.tag_name || "1.2.0-canary.3",
        name: latestRaw.name || latestRaw.tag_name || "Latest Release",
        channel: inferChannel(latestRaw),
        published_at: latestRaw.published_at || "",
        html_url: isSafeHttpsUrl(latestRaw.html_url) ? latestRaw.html_url : "",
        download_url: mappedAssets[0] ? mappedAssets[0].download_url : "",
        release_notes: parseNotesLines(latestRaw.body),
        total_downloads: latestDownloads,
        assets: mappedAssets,
      },
      history: history,
    };
  }

  function loadFallback() {
    try {
      const cached = window.localStorage.getItem(cacheStorageKey);
      if (cached && cached.length <= 262144) {
        const parsed = JSON.parse(cached);
        if (parsed && parsed.latest && !hasUnsafeJsonKeys(parsed, 0)) {
          parsed.data_source = "browser_cache";
          renderReleasePortal(parsed);
        }
      }
    } catch (_) {
      // Ignore invalid cache.
    }

    return fetchWithTimeout(FALLBACK_URL, { cache: "no-store" }, 4000)
      .then(function (res) {
        if (!res.ok) throw new Error("Fallback unavailable");
        return res.json();
      })
      .then(function (data) {
        if (!hasUnsafeJsonKeys(data, 0)) {
          renderReleasePortal(data);
        }
      })
      .catch(function () {
        // Leave existing UI content intact if local file fetch is blocked.
      });
  }

  function loadLiveReleases() {
    const repoInfo = detectPublicRepoFromPagesUrl();
    if (!repoInfo) {
      return loadFallback();
    }
    if (activeLiveController) {
      activeLiveController.abort();
    }
    const controller = "AbortController" in window ? new AbortController() : null;
    activeLiveController = controller;

    const apiUrl =
      "https://api.github.com/repos/" +
      encodeURIComponent(repoInfo.owner) +
      "/" +
      encodeURIComponent(repoInfo.repo) +
      "/releases?per_page=8";

    return fetchWithTimeout(
      apiUrl,
      { headers: { Accept: "application/vnd.github+json" } },
      6000,
      controller ? controller.signal : undefined
    )
      .then(function (res) {
        if (!res.ok) throw new Error("GitHub API status " + res.status);
        return res.json();
      })
      .then(function (releases) {
        if (activeLiveController !== controller) return;
        if (!Array.isArray(releases) || hasUnsafeJsonKeys(releases, 0)) {
          throw new Error("Unexpected API payload");
        }
        const mapped = mapGitHubReleasesToPayload(releases);
        if (!mapped) throw new Error("No published releases");
        try {
          window.localStorage.setItem(cacheStorageKey, JSON.stringify(mapped));
        } catch (_) {
          // Ignore storage quota errors.
        }
        renderReleasePortal(mapped);
      })
      .catch(function (err) {
        if (err && err.name === "AbortError") return;
        return loadFallback();
      })
      .finally(function () {
        if (activeLiveController === controller) {
          activeLiveController = null;
        }
      });
  }

  const refreshBtn = document.getElementById("refreshReleaseBtn");
  if (refreshBtn) {
    refreshBtn.addEventListener("click", function () {
      refreshBtn.textContent = "Refreshing\u2026";
      refreshBtn.disabled = true;
      loadLiveReleases().finally(function () {
        refreshBtn.textContent = "Refresh Live Data";
        refreshBtn.disabled = false;
      });
    });
  }

  // Editorial scroll reading progress indicator (passive, zero layout thrash)
  const readingBar = document.getElementById("rnqReadingProgress");
  const readingPctLabel = document.getElementById("rnqReadPercentLabel");
  if (readingBar || readingPctLabel) {
    let scrollRaf = null;
    function updateReadingProgress() {
      scrollRaf = null;
      const docEl = document.documentElement;
      const maxScroll = Math.max(0, docEl.scrollHeight - window.innerHeight);
      const pct = maxScroll <= 0 ? 100 : Math.min(100, Math.max(0, Math.round((window.scrollY / maxScroll) * 100)));
      if (readingBar) readingBar.style.width = pct + "%";
      if (readingPctLabel) readingPctLabel.textContent = pct + "% read";
    }
    window.addEventListener("scroll", function () {
      if (scrollRaf === null) {
        scrollRaf = window.requestAnimationFrame(updateReadingProgress);
      }
    }, { passive: true });
    window.addEventListener("resize", updateReadingProgress, { passive: true });
    updateReadingProgress();
  }

  // Load fallback immediately for instant paint, then refresh from live API when hosted publicly.
  loadFallback().finally(function () {
    loadLiveReleases();
  });

  // Server-Proxied Closed Beta & Developer Studio (zero secrets, zero localStorage tokens)
  let memoryProxyOrigin = "";
  let memoryTurnstileSiteKey = "";
  let memoryDevSessionToken = "";
  let betaTurnstileWidgetId = null;
  let devTurnstileWidgetId = null;
  let betaTurnstileToken = "";
  let devTurnstileToken = "";
  let turnstileLoadPromise = null;

  const proxyBadge = document.getElementById("proxyConnectionBadge");
  const proxyOriginInput = document.getElementById("proxyOriginInput");
  const turnstileSiteKeyInput = document.getElementById("turnstileSiteKeyInput");
  const connectProxyBtn = document.getElementById("connectProxyBtn");
  const clearProxyBtn = document.getElementById("clearProxyBtn");
  const proxyConfigStatus = document.getElementById("proxyConfigStatus");

  const betaForm = document.getElementById("betaApplyForm");
  const betaSubmitBtn = document.getElementById("betaSubmitBtn");
  const betaStatusBanner = document.getElementById("betaStatusBanner");

  const devLoginForm = document.getElementById("devLoginForm");
  const devPasscodeInput = document.getElementById("devPasscodeInput");
  const devLoginBtn = document.getElementById("devLoginBtn");
  const devLockBtn = document.getElementById("devLockBtn");
  const devSessionBadge = document.getElementById("devSessionBadge");
  const devStatusBanner = document.getElementById("devStatusBanner");
  const devDispatchForm = document.getElementById("devDispatchForm");

  function setStatusBanner(bannerEl, tone, message) {
    if (!bannerEl) return;
    if (!message) {
      bannerEl.classList.add("rnq-hidden");
      bannerEl.textContent = "";
      bannerEl.removeAttribute("data-tone");
      return;
    }
    bannerEl.classList.remove("rnq-hidden");
    bannerEl.setAttribute("data-tone", tone);
    bannerEl.textContent = String(message);
  }

  function cleanClientText(raw, maxLen) {
    return String(raw || "").replace(/[\u0000-\u001F\u007F]/g, " ").trim().slice(0, maxLen);
  }

  function refreshDevSessionUi(message) {
    const unlocked = Boolean(memoryDevSessionToken);
    if (devSessionBadge) {
      devSessionBadge.textContent = unlocked ? "Authenticated" : "Locked";
      devSessionBadge.className = unlocked ? "badge badge-cyan" : "badge badge-emerald";
    }
    if (devLockBtn) devLockBtn.classList.toggle("rnq-hidden", !unlocked);
    if (devDispatchForm) devDispatchForm.classList.toggle("rnq-hidden", !unlocked);
    if (message) {
      setStatusBanner(devStatusBanner, unlocked ? "ok" : "error", message);
    }
  }

  function ensureTurnstileLoaded() {
    if (window.turnstile && typeof window.turnstile.render === "function") {
      return Promise.resolve(window.turnstile);
    }
    if (turnstileLoadPromise) return turnstileLoadPromise;
    turnstileLoadPromise = new Promise(function (resolve, reject) {
      const existing = document.querySelector('script[src^="https://challenges.cloudflare.com/turnstile/"]');
      if (existing) {
        existing.addEventListener("load", function () {
          resolve(window.turnstile);
        }, { once: true });
        existing.addEventListener("error", reject, { once: true });
        return;
      }
      const script = document.createElement("script");
      script.src = "https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit";
      script.async = true;
      script.defer = true;
      script.onload = function () {
        if (window.turnstile) resolve(window.turnstile);
        else reject(new Error("Turnstile unavailable"));
      };
      script.onerror = function () {
        reject(new Error("Turnstile failed to load"));
      };
      document.head.appendChild(script);
    });
    return turnstileLoadPromise;
  }

  function mountTurnstileWidgets(siteKey) {
    const betaMount = document.getElementById("betaTurnstileMount");
    const devMount = document.getElementById("devTurnstileMount");
    clearNode(betaMount);
    clearNode(devMount);
    betaTurnstileToken = "";
    devTurnstileToken = "";
    betaTurnstileWidgetId = null;
    devTurnstileWidgetId = null;
    if (!siteKey) return Promise.resolve();

    return ensureTurnstileLoaded().then(function (ts) {
      if (betaMount) {
        betaTurnstileWidgetId = ts.render(betaMount, {
          sitekey: siteKey,
          callback: function (token) { betaTurnstileToken = token; },
          "expired-callback": function () { betaTurnstileToken = ""; },
        });
      }
      if (devMount) {
        devTurnstileWidgetId = ts.render(devMount, {
          sitekey: siteKey,
          callback: function (token) { devTurnstileToken = token; },
          "expired-callback": function () { devTurnstileToken = ""; },
        });
      }
    });
  }

  function resetTurnstileWidget(widgetId, target) {
    if (target === "beta") betaTurnstileToken = "";
    if (target === "dev") devTurnstileToken = "";
    if (window.turnstile && widgetId !== null && typeof window.turnstile.reset === "function") {
      try {
        window.turnstile.reset(widgetId);
      } catch (_) {
        // Ignore widget reset errors.
      }
    }
  }

  if (connectProxyBtn) {
    connectProxyBtn.addEventListener("click", function () {
      const originRaw = cleanClientText(proxyOriginInput ? proxyOriginInput.value : "", 200).replace(/\/+$/, "");
      const siteKeyRaw = cleanClientText(turnstileSiteKeyInput ? turnstileSiteKeyInput.value : "", 120);
      if (!isSafeHttpsUrl(originRaw)) {
        if (proxyConfigStatus) proxyConfigStatus.textContent = "Enter a valid HTTPS Worker proxy URL.";
        return;
      }
      if (!/^[A-Za-z0-9_-]{12,100}$/.test(siteKeyRaw)) {
        if (proxyConfigStatus) proxyConfigStatus.textContent = "Enter your public Cloudflare Turnstile site key.";
        return;
      }
      connectProxyBtn.disabled = true;
      if (proxyConfigStatus) proxyConfigStatus.textContent = "Checking Worker proxy health\u2026";
      fetchWithTimeout(originRaw + "/api/health", { method: "GET" }, 5000)
        .then(function (res) {
          if (!res.ok) throw new Error("Health check failed");
          return res.json();
        })
        .then(function (health) {
          if (!health || health.ok !== true || hasUnsafeJsonKeys(health, 0)) {
            throw new Error("Invalid proxy health response");
          }
          memoryProxyOrigin = originRaw;
          memoryTurnstileSiteKey = siteKeyRaw;
          if (proxyBadge) {
            proxyBadge.textContent = health.configured ? "Proxy Ready \u00B7 Protected" : "Proxy Connected \u00B7 Unconfigured";
            proxyBadge.className = health.configured ? "badge badge-emerald" : "badge badge-amber";
          }
          if (proxyConfigStatus) {
            proxyConfigStatus.textContent = health.configured
              ? "Server proxy connected cleanly. Zero secrets stored in browser."
              : "Worker reachable, but server secrets are not provisioned yet.";
          }
          return mountTurnstileWidgets(siteKeyRaw);
        })
        .catch(function () {
          memoryProxyOrigin = "";
          memoryTurnstileSiteKey = "";
          if (proxyBadge) {
            proxyBadge.textContent = "Read-Only \u00B7 Proxy Unset";
            proxyBadge.className = "badge badge-amber";
          }
          if (proxyConfigStatus) {
            proxyConfigStatus.textContent = "Could not connect to Worker proxy or bot check.";
          }
        })
        .finally(function () {
          connectProxyBtn.disabled = false;
        });
    });
  }

  if (clearProxyBtn) {
    clearProxyBtn.addEventListener("click", function () {
      memoryProxyOrigin = "";
      memoryTurnstileSiteKey = "";
      memoryDevSessionToken = "";
      if (proxyOriginInput) proxyOriginInput.value = "";
      if (turnstileSiteKeyInput) turnstileSiteKeyInput.value = "";
      if (devPasscodeInput) devPasscodeInput.value = "";
      mountTurnstileWidgets("");
      if (proxyBadge) {
        proxyBadge.textContent = "Read-Only \u00B7 Proxy Unset";
        proxyBadge.className = "badge badge-amber";
      }
      if (proxyConfigStatus) proxyConfigStatus.textContent = "Disconnected. Public portal remains read-only.";
      refreshDevSessionUi("");
      setStatusBanner(betaStatusBanner, "", "");
      setStatusBanner(devStatusBanner, "", "");
    });
  }

  if (betaForm) {
    betaForm.addEventListener("submit", function (event) {
      event.preventDefault();
      if (!memoryProxyOrigin) {
        setStatusBanner(betaStatusBanner, "error", "Connect your HTTPS Worker proxy above before submitting Closed Beta requests.");
        return;
      }
      const device = cleanClientText(document.getElementById("betaDeviceInput")?.value, 32).toLowerCase();
      const region = cleanClientText(document.getElementById("betaRegionInput")?.value, 16).toLowerCase();
      const currentBuild = cleanClientText(document.getElementById("betaBuildInput")?.value, 32);
      const handle = cleanClientText(document.getElementById("betaHandleInput")?.value, 40).replace(/^@+/, "");
      const email = cleanClientText(document.getElementById("betaEmailInput")?.value, 160).toLowerCase();
      const note = cleanClientText(document.getElementById("betaNoteInput")?.value, 400);
      const consent = Boolean(document.getElementById("betaConsentCheck")?.checked);

      if (!/^[a-z0-9_-]{2,32}$/.test(device)) {
        setStatusBanner(betaStatusBanner, "error", "Device codename must be 2\u201332 lowercase letters, numbers, dashes, or underscores.");
        return;
      }
      if (!/^[a-z0-9_-]{2,16}$/.test(region)) {
        setStatusBanner(betaStatusBanner, "error", "Region code must be 2\u201316 lowercase letters or numbers.");
        return;
      }
      if (!handle && !email) {
        setStatusBanner(betaStatusBanner, "error", "Provide either a tester handle or email address.");
        return;
      }
      if (email && !/^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,120}\.[A-Za-z]{2,24}$/.test(email)) {
        setStatusBanner(betaStatusBanner, "error", "Enter a valid email address or leave blank.");
        return;
      }
      if (!consent) {
        setStatusBanner(betaStatusBanner, "error", "Please accept the pre-release testing acknowledgment.");
        return;
      }
      if (!betaTurnstileToken) {
        setStatusBanner(betaStatusBanner, "error", "Complete the bot verification challenge first.");
        return;
      }

      if (betaSubmitBtn) betaSubmitBtn.disabled = true;
      setStatusBanner(betaStatusBanner, "ok", "Verifying and submitting request\u2026");
      fetchWithTimeout(
        memoryProxyOrigin + "/api/beta/apply",
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            device: device,
            region: region,
            currentBuild: currentBuild,
            handle: handle,
            email: email,
            note: note,
            consent: consent,
            turnstileToken: betaTurnstileToken,
          }),
        },
        8000
      )
        .then(function (res) {
          return res.json().catch(function () { return { ok: false, message: "Request failed." }; }).then(function (body) {
            if (!res.ok || !body.ok || hasUnsafeJsonKeys(body, 0)) {
              throw new Error(body.message || "Submission rejected.");
            }
            betaForm.reset();
            setStatusBanner(
              betaStatusBanner,
              "ok",
              (body.message || "Submitted.") + (body.referenceId ? " Reference: " + body.referenceId : "")
            );
          });
        })
        .catch(function (err) {
          setStatusBanner(betaStatusBanner, "error", err && err.message ? err.message : "Could not submit request.");
        })
        .finally(function () {
          resetTurnstileWidget(betaTurnstileWidgetId, "beta");
          if (betaSubmitBtn) betaSubmitBtn.disabled = false;
        });
    });
  }

  if (devLoginForm) {
    devLoginForm.addEventListener("submit", function (event) {
      event.preventDefault();
      if (!memoryProxyOrigin) {
        setStatusBanner(devStatusBanner, "error", "Connect your HTTPS Worker proxy above to authenticate Developer Mode.");
        return;
      }
      const passcode = cleanClientText(devPasscodeInput ? devPasscodeInput.value : "", 128);
      if (!passcode) {
        setStatusBanner(devStatusBanner, "error", "Enter your private developer passcode.");
        return;
      }
      if (!devTurnstileToken) {
        setStatusBanner(devStatusBanner, "error", "Complete the bot verification challenge first.");
        return;
      }
      if (devLoginBtn) devLoginBtn.disabled = true;
      setStatusBanner(devStatusBanner, "ok", "Verifying passcode on server\u2026");

      fetchWithTimeout(
        memoryProxyOrigin + "/api/dev/login",
        {
          method: "POST",
          credentials: "include",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            passcode: passcode,
            turnstileToken: devTurnstileToken,
          }),
        },
        8000
      )
        .then(function (res) {
          return res.json().catch(function () { return { ok: false, message: "Authentication failed." }; }).then(function (body) {
            if (!res.ok || !body.ok || !body.token || hasUnsafeJsonKeys(body, 0)) {
              throw new Error(body.message || "Authentication rejected.");
            }
            memoryDevSessionToken = String(body.token);
            if (devPasscodeInput) devPasscodeInput.value = "";
            refreshDevSessionUi("Server session active for " + Math.round((body.expiresInSeconds || 900) / 60) + " min.");
          });
        })
        .catch(function (err) {
          memoryDevSessionToken = "";
          refreshDevSessionUi(err && err.message ? err.message : "Authentication failed.");
        })
        .finally(function () {
          resetTurnstileWidget(devTurnstileWidgetId, "dev");
          if (devLoginBtn) devLoginBtn.disabled = false;
        });
    });
  }

  if (devLockBtn) {
    devLockBtn.addEventListener("click", function () {
      const originSnapshot = memoryProxyOrigin;
      memoryDevSessionToken = "";
      if (devPasscodeInput) devPasscodeInput.value = "";
      refreshDevSessionUi("Developer session locked.");
      if (originSnapshot) {
        fetchWithTimeout(originSnapshot + "/api/dev/logout", { method: "POST", credentials: "include" }, 3000)
          .catch(function () { /* Ignore network cleanup errors. */ });
      }
    });
  }

  if (devDispatchForm) {
    devDispatchForm.addEventListener("submit", function (event) {
      event.preventDefault();
      if (!memoryProxyOrigin || !memoryDevSessionToken) {
        refreshDevSessionUi("Session expired. Verify your passcode again.");
        return;
      }
      const action = cleanClientText(document.getElementById("devActionSelect")?.value, 32);
      const device = cleanClientText(document.getElementById("devDispatchDeviceInput")?.value, 32).toLowerCase();
      const region = cleanClientText(document.getElementById("devDispatchRegionInput")?.value, 16).toLowerCase();
      const releaseId = cleanClientText(document.getElementById("devDispatchReleaseInput")?.value, 64);
      const expectedSha = cleanClientText(document.getElementById("devDispatchShaInput")?.value, 48).toLowerCase();

      if (!/^[a-z0-9_-]{2,32}$/.test(device) || !/^[a-z0-9_-]{2,16}$/.test(region)) {
        setStatusBanner(devStatusBanner, "error", "Valid lowercase device and region are required.");
        return;
      }
      if (expectedSha && expectedSha !== "missing" && !/^[0-9a-f]{40}$/.test(expectedSha)) {
        setStatusBanner(devStatusBanner, "error", "Manifest SHA must be 40 lowercase hex characters or 'missing'.");
        return;
      }

      fetchWithTimeout(
        memoryProxyOrigin + "/api/dev/dispatch",
        {
          method: "POST",
          credentials: "include",
          headers: {
            "Content-Type": "application/json",
            Authorization: "Bearer " + memoryDevSessionToken,
          },
          body: JSON.stringify({
            action: action,
            device: device,
            region: region,
            releaseId: releaseId,
            expectedSha: expectedSha,
          }),
        },
        8000
      )
        .then(function (res) {
          return res.json().catch(function () { return { ok: false, message: "Dispatch failed." }; }).then(function (body) {
            if (res.status === 401) {
              memoryDevSessionToken = "";
              refreshDevSessionUi("Session expired. Please authenticate again.");
              return;
            }
            if (!res.ok || !body.ok || hasUnsafeJsonKeys(body, 0)) {
              throw new Error(body.message || "Dispatch rejected.");
            }
            setStatusBanner(devStatusBanner, "ok", body.message || "Workflow dispatched cleanly.");
          });
        })
        .catch(function (err) {
          setStatusBanner(devStatusBanner, "error", err && err.message ? err.message : "Dispatch failed.");
        });
    });
  }

  window.addEventListener("beforeunload", function () {
    memoryDevSessionToken = "";
  });
})();

