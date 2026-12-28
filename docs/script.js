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

  function channelPillClass(channel) {
    const lower = String(channel || "").toLowerCase();
    if (lower.includes("beta")) return "status-pill pill-indigo";
    if (lower.includes("early") || lower.includes("alpha")) return "status-pill pill-cyan";
    return "status-pill pill-emerald";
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

  // Scroll reveal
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
      { threshold: 0.1 }
    );
    revealEls.forEach(function (el) {
      observer.observe(el);
    });
  }

  // Release Portal Rendering
  let currentShaValue = "";

  function setText(id, value) {
    const el = document.getElementById(id);
    if (el) el.textContent = value;
  }

  function renderReleasePortal(payload) {
    const latest = payload.latest || {};
    const assets = Array.isArray(latest.assets) ? latest.assets : [];
    const primaryAsset = assets.find(function (a) {
      return typeof a.name === "string" && a.name.toLowerCase().endsWith(".apk");
    }) || assets[0] || null;
    const isLive = payload.data_source === "github_releases_live";
    const isCachedStorage = payload.data_source === "browser_cache";

    const tag = latest.tag_name || "v5.0";
    const channel = latest.channel || "Stable";
    const publishedText = formatDate(latest.published_at);
    const totalDownloads = typeof latest.total_downloads === "number" ? latest.total_downloads : null;
    const formattedDownloads = formatCount(totalDownloads);

    setText("heroVersionBadge", tag + " \u00B7 " + channel);
    const sourceBadge = document.getElementById("dataSourceBadge");
    if (sourceBadge) {
      sourceBadge.textContent = isLive
        ? "Live Release Data"
        : isCachedStorage
          ? "Cached Release Data"
          : "Cached Fallback";
      sourceBadge.className = isLive ? "status-pill pill-emerald" : "status-pill pill-amber";
    }

    setText("metaTag", tag);
    setText("metaChannel", channel + " track");
    setText("metaDate", publishedText);
    setText("metaSourceSub", isLive ? "From GitHub Releases API" : "Cached / offline snapshot");
    setText("metaSize", primaryAsset ? formatBytes(primaryAsset.size_bytes) : "\u2014");
    setText(
      "metaAssetCount",
      assets.length === 1 ? "1 package listed" : assets.length + " packages listed"
    );

    setText("metaDownloads", formattedDownloads !== null ? formattedDownloads : "Offline");
    setText(
      "metaDownloadsSub",
      isLive
        ? "Cumulative across latest assets"
        : formattedDownloads !== null
          ? "Cached cumulative count"
          : "Live counts unavailable offline"
    );

    setText(
      "releaseStatusSummary",
      isLive
        ? "Showing live public release metadata and cumulative asset downloads."
        : "Showing safe cached fallback metadata (offline, local preview, or API rate limit reached)."
    );
    setText(
      "heroMetaNote",
      isLive
        ? "Latest public release: " + tag + " (" + publishedText + ") \u00B7 " + (formattedDownloads || "0") + " total downloads"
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
        heroBtn.setAttribute("href", "#release-hub");
        heroBtn.removeAttribute("rel");
        if (heroLabel) heroLabel.textContent = "View Release Details";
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
    currentShaValue = (primaryAsset && primaryAsset.sha256) || latest.sha256 || "Not published in release notes";
    setText("metaSha256", currentShaValue);

    // Estimated Rollout / Adoption (explicitly marked estimated/cached — never faked live users)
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
        adoptionBadge.className = "status-pill pill-cyan";
      }
      if (adoptionFill) adoptionFill.style.width = adoptionPercent + "%";
      if (adoptionWrap) adoptionWrap.setAttribute("aria-valuenow", String(adoptionPercent));
      if (adoptionNote) {
        adoptionNote.textContent =
          "Estimated share of cumulative downloads on the latest release vs. recent releases. Active-user telemetry is not collected.";
      }
    } else {
      if (adoptionBadge) {
        adoptionBadge.textContent = isLive ? "Estimated (Pending)" : "Estimated / Cached";
        adoptionBadge.className = "status-pill pill-amber";
      }
      if (adoptionFill) adoptionFill.style.width = "0%";
      if (adoptionWrap) adoptionWrap.setAttribute("aria-valuenow", "0");
      if (adoptionNote) {
        adoptionNote.textContent =
          latest.estimated_rollout_label ||
          "Exact active-user telemetry is not collected for privacy. Adoption estimates appear only when live cumulative release downloads are available.";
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
          makeEl("p", "muted-note", "No downloadable release assets are listed yet.")
        );
      } else {
        assets.forEach(function (asset) {
          const row = makeEl("div", "asset-row");
          const info = makeEl("div", "asset-info");
          info.appendChild(makeEl("div", "asset-name mono", asset.name || "release-asset"));
          const dlText = formatCount(asset.download_count);
          const metaParts = [
            "Size: " + formatBytes(asset.size_bytes),
            "Downloads: " + (dlText !== null ? dlText : "Cached / unavailable"),
          ];
          if (asset.sha256) {
            const shortSha = String(asset.sha256).length > 22
              ? String(asset.sha256).slice(0, 16) + "\u2026"
              : String(asset.sha256);
            metaParts.push("SHA-256: " + shortSha);
          }
          info.appendChild(makeEl("div", "asset-meta mono", metaParts.join("  \u00B7  ")));
          row.appendChild(info);

          const actions = makeEl("div", "asset-actions");
          if (isSafeHttpsUrl(asset.download_url)) {
            const dlLink = makeEl("a", "btn btn-primary btn-compact", "Download");
            dlLink.setAttribute("href", asset.download_url);
            dlLink.setAttribute("rel", "noopener noreferrer");
            actions.appendChild(dlLink);
          } else {
            actions.appendChild(makeEl("span", "status-pill pill-amber", "Fallback Entry"));
          }
          row.appendChild(actions);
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
          makeEl("p", "muted-note", "No release history records are cached yet.")
        );
      } else {
        historyItems.forEach(function (item) {
          const card = makeEl("article", "glass-card interactive-glass history-card");
          const top = makeEl("div", "history-top");
          const titleGroup = makeEl("div", "history-title-group");
          titleGroup.appendChild(makeEl("h3", "mono", item.tag_name || "v5.0"));
          titleGroup.appendChild(makeEl("span", channelPillClass(item.channel), item.channel || "Stable"));
          if (item.name && item.name !== item.tag_name) {
            titleGroup.appendChild(makeEl("span", "history-meta", item.name));
          }
          top.appendChild(titleGroup);
          top.appendChild(makeEl("span", "history-meta mono", formatDate(item.published_at)));
          card.appendChild(top);

          const dlCount = formatCount(item.download_count);
          const metaLine = [
            "Size: " + formatBytes(item.size_bytes),
            "Downloads: " + (dlCount !== null ? dlCount : "Offline / cached"),
            "SHA-256: " + (item.sha256 ? String(item.sha256).slice(0, 18) : "Pending"),
          ].join("  \u00B7  ");
          card.appendChild(makeEl("div", "history-meta mono", metaLine));
          card.appendChild(makeEl("p", "history-summary", item.summary || "Verified release milestone."));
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

  // Runtime GitHub Pages owner/repo discovery (no hardcoded private repo URLs).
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
      app_name: "ROMsNquery",
      data_source: "github_releases_live",
      is_estimated: true,
      history_total_downloads: historyTotalDownloads,
      latest: {
        tag_name: latestRaw.tag_name || "v5.0",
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
        // Leave existing UI content intact if local file fetch is blocked (e.g. file://).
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

  // Load fallback immediately for instant paint, then refresh from live API when hosted publicly.
  loadFallback().finally(function () {
    loadLiveReleases();
  });
})();
