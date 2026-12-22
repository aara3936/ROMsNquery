(function () {
  const root = document.documentElement;
  const toggle = document.getElementById("themeToggle");
  const pointerGlow = document.getElementById("pointerGlow");
  const prefersReducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const storageKey = "ota_forge_docs_theme";

  function applyTheme(theme) {
    const valid = theme === "light" ? "light" : "dark";
    root.setAttribute("data-theme", valid);
    if (toggle) {
      toggle.setAttribute("aria-pressed", String(valid === "light"));
    }
  }

  try {
    const saved = window.localStorage.getItem(storageKey);
    if (saved === "light" || saved === "dark") {
      applyTheme(saved);
    } else if (window.matchMedia("(prefers-color-scheme: light)").matches) {
      applyTheme("light");
    }
  } catch (_) {
    // Ignore storage access errors in private browsing contexts.
  }

  if (toggle) {
    toggle.addEventListener("click", function () {
      const next = root.getAttribute("data-theme") === "light" ? "dark" : "light";
      applyTheme(next);
      try {
        window.localStorage.setItem(storageKey, next);
      } catch (_) {
        // Ignore storage errors.
      }
    });
  }

  if (!prefersReducedMotion && pointerGlow) {
    let rafId = null;
    let targetX = window.innerWidth * 0.5;
    let targetY = window.innerHeight * 0.25;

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
      { threshold: 0.12 }
    );
    revealEls.forEach(function (el) {
      observer.observe(el);
    });
  }
})();
