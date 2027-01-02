(function () {
  const root = document.documentElement;
  const toggle = document.getElementById("themeToggle");
  const pointerGlow = document.getElementById("pointerGlow");
  const prefersReducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const themeStorageKey = "romsnquery_docs_theme";
  const cacheStorageKey = "romsnquery_release_cache_v5";
  const legacyCacheKeys = ["romsnquery_release_cache_v1", "romsnquery_release_cache_v2", "romsnquery_release_cache_v4"];
  const FALLBACK_URL = "data/latest.json";

  // Purge legacy cache entries on v5 load so stale metadata never resurrects.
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

  // Locale tagline preview (EN / Urdu RTL / Chinese)
  const localeCopy = {
    en: "Calm, verified Android updates ready for everyday devices.",
    ur: "روزمرہ ڈیوائسز کے لیے پرسکون اور تصدیق شدہ اینڈرائیڈ اپ ڈیٹس۔",
    zh: "为日常设备打造的安静、可验证的 Android 系统更新体验。",
  };
  const localeBtns = document.querySelectorAll(".locale-btn");
  const localeTagline = document.getElementById("localeTagline");
  localeBtns.forEach(function (btn) {
    btn.addEventListener("click", function () {
      const lang = btn.getAttribute("data-lang") || "en";
      localeBtns.forEach(function (other) {
        other.setAttribute("aria-pressed", String(other === btn));
      });
      if (localeTagline) {
        localeTagline.setAttribute("data-locale", lang);
        localeTagline.textContent = localeCopy[lang] || localeCopy.en;
      }
    });
  });

  // Interactive Channel Comparison tabs
  const channelData = {
    stable: {
      badge: "Default Track",
      badgeClass: "badge badge-emerald",
      title: "Stable Channel",
      desc: "Recommended for everyday phones. Verified public releases with automatic SHA-256 checksum checks and 30% battery safety gating.",
      items: [
        "No sign-up, token, or application required",
        "HTTPS delivery with strict SHA-256 digest gate",
        "Offline release history preserved automatically",
        "Clear pause/halt safety messaging whenever needed",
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
        "Maintainer reviews stay strictly inside locked Admin Mode",
      ],
    },
  };

  const channelTabs = document.querySelectorAll(".channel-tab");
  const channelPanel = document.getElementById("channelDetailPanel");
  const channelChecklist = document.getElementById("channelChecklist");

  function renderChannel(key) {
    const info = channelData[key] || channelData.stable;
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

  renderChannel("stable");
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

    const tag = latest.tag_name || "1.2.0-canary.2";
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
          head.appendChild(makeEl("h3", "mono", item.tag_name || "1.2.0-canary.2"));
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
        tag_name: latestRaw.tag_name || "1.2.0-canary.2",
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

