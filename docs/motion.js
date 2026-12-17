/* Rasayel site motion. Plain script, no libraries, nothing sent anywhere.
   - Story timeline: a progress line fills as you scroll, each stage "passes" (node turns
     green with a check), and a sticky CI-style panel shows the current year and stage.
   - The screenshot row slides on its own in a loop (pauses on hover, touch, focus or the arrows).
   - Elements fade in as they enter the screen; the verse appears word by word; numbers count up.
   With prefers-reduced-motion content is shown at once and nothing animates;
   the line and the stage panel still follow the scroll position, without transitions. */
(function () {
  var root = document.documentElement;
  var reduce = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  var tl = document.getElementById("tl");
  if (!tl) return;

  var evs = Array.prototype.slice.call(tl.querySelectorAll(".ev"));
  var panelYear = document.getElementById("sp-year");
  var panelTitle = document.getElementById("sp-title");
  var panelStage = document.getElementById("sp-stage");
  var panelState = document.getElementById("sp-state");
  var panelBar = document.getElementById("sp-bar");
  var card = panelYear && panelYear.closest(".sp-card");

  /* What each stage shows in the panel: the year it belongs to and its title. */
  var year = "2024";
  var stages = [];
  Array.prototype.forEach.call(tl.children, function (el) {
    var y = el.querySelector && el.querySelector(".year");
    if (y) year = y.textContent.trim();
    if (el.classList.contains("month")) year = "2026";
    if (!el.classList.contains("ev")) return;
    var when = el.querySelector(".when");
    var h = el.querySelector("h3");
    var gold = el.classList.contains("gold"), next = el.classList.contains("next");
    stages.push({
      el: el, year: year,
      title: (when ? when.childNodes[0].textContent.trim() + " · " : "") + (h ? h.textContent.trim() : ""),
      color: next ? "#8fb4ff" : gold ? "#d8ad5c" : "#4ade80",
      next: next
    });
  });
  var total = stages.length;
  if (panelBar) {
    stages.forEach(function () { panelBar.appendChild(document.createElement("i")); });
  }
  var segs = panelBar ? panelBar.children : [];

  /* Reveal on enter. */
  var revealables = [];
  evs.forEach(function (ev) { ev.classList.add("rv"); revealables.push(ev); });
  Array.prototype.forEach.call(document.querySelectorAll(".month, .verse, .features li, .qgrid div, .info > div, .shots figure"), function (el) {
    if (el.classList.contains("verse")) {
      /* The verse hides behind a clip-path, which Chrome counts as zero visible area for
         IntersectionObserver, so watch an unclipped wrapper instead. */
      var wrap = document.createElement("div");
      wrap.className = "verse-wrap";
      el.parentNode.insertBefore(wrap, el);
      wrap.appendChild(el);
      el = wrap;
    } else {
      el.classList.add("rv");
    }
    revealables.push(el);
  });
  /* Stagger cards in a row. */
  Array.prototype.forEach.call(document.querySelectorAll(".features, .qgrid, .info, .shots"), function (group) {
    Array.prototype.forEach.call(group.children, function (c, i) { c.style.transitionDelay = (i % 3) * 90 + "ms"; });
  });

  /* Verse word by word: wrap whole words only, so Arabic shaping is untouched. */
  var q = document.querySelector(".verse q");
  if (q) {
    var words = q.textContent.split(" ");
    q.textContent = "";
    words.forEach(function (w, i) {
      var s = document.createElement("span");
      s.className = "w"; s.style.setProperty("--i", i); s.textContent = w;
      q.appendChild(s);
      if (i < words.length - 1) q.appendChild(document.createTextNode(" "));
    });
  }

  /* Count-ups for the numbers band and the big years. */
  function countUp(el, to, from, ms) {
    var suffix = el.textContent.replace(/^[\d\s]+/, "");
    var t0 = null;
    function f(t) {
      if (!t0) t0 = t;
      var k = Math.min(1, (t - t0) / ms), e = 1 - Math.pow(1 - k, 3);
      el.textContent = Math.round(from + (to - from) * e) + suffix;
      if (k < 1) requestAnimationFrame(f);
    }
    requestAnimationFrame(f);
  }
  var counters = Array.prototype.slice.call(document.querySelectorAll(".num, .tl .year"));

  if (reduce || !("IntersectionObserver" in window)) {
    revealables.forEach(function (el) { el.classList.add("in"); });
  } else {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (!e.isIntersecting) return;
        e.target.classList.add("in");
        io.unobserve(e.target);
      });
    }, { rootMargin: "0px 0px -12% 0px", threshold: 0.12 });
    revealables.forEach(function (el) { io.observe(el); });

    var co = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (!e.isIntersecting) return;
        var el = e.target, n = parseInt(el.textContent, 10);
        if (!isNaN(n)) countUp(el, n, el.classList.contains("year") ? n - 26 : 0, el.classList.contains("year") ? 1400 : 1200);
        co.unobserve(el);
      });
    }, { threshold: 0.6 });
    counters.forEach(function (el) { co.observe(el); });
  }

  /* Scroll-driven progress. */
  var phones = Array.prototype.slice.call(document.querySelectorAll(".phones img"));
  var lastActive = -1, ticking = false;

  function setPanel(i) {
    if (!panelYear || i === lastActive) return;
    var s = stages[Math.max(i, 0)];
    var yearChanged = panelYear.textContent !== s.year;
    panelYear.textContent = s.year;
    panelTitle.textContent = s.title;
    if (!reduce) {
      if (yearChanged) { panelYear.classList.remove("flip"); void panelYear.offsetWidth; panelYear.classList.add("flip"); }
      panelTitle.classList.remove("flip"); void panelTitle.offsetWidth; panelTitle.classList.add("flip");
    }
    var n = Math.max(i, 0) + 1;
    panelStage.textContent = "stage " + (n < 10 ? "0" : "") + n + "/" + total;
    panelState.textContent = s.next ? "running" : i < 0 ? "queued" : "passed";
    card.style.setProperty("--accent", s.color);
    for (var k = 0; k < segs.length; k++) {
      segs[k].className = k < n && !(stages[k].next) ? "on" : (k === n - 1 && stages[k].next ? "run" : "");
      segs[k].style.setProperty("--seg", stages[k].color);
    }
    lastActive = i;
  }

  function update() {
    ticking = false;
    var vh = window.innerHeight, line = vh * 0.62;
    var r = tl.getBoundingClientRect();
    var p = Math.max(0, Math.min(1, (line - r.top) / r.height));
    tl.style.setProperty("--p", p.toFixed(4));

    var active = -1;
    stages.forEach(function (s, i) {
      var top = s.el.getBoundingClientRect().top + 10;
      var passed = top < line;
      s.el.classList.toggle("passed", passed);
      if (passed) active = i;
    });
    setPanel(active);

    /* Year fill inside the panel: how far through the current year's stages we are. */
    if (panelYear && active >= 0) {
      var y = stages[active].year, idx = [], k;
      for (k = 0; k < stages.length; k++) if (stages[k].year === y) idx.push(k);
      var pos = idx.indexOf(active) + 1;
      panelYear.style.setProperty("--yp", Math.round(pos / idx.length * 100) + "%");
    }

    if (!reduce) {
      var sy = window.scrollY;
      phones.forEach(function (img, i) { img.style.translate = "0 " + (sy * (i ? -0.07 : 0.04)).toFixed(1) + "px"; });
    }
  }
  function onScroll() { if (!ticking) { ticking = true; requestAnimationFrame(update); } }
  window.addEventListener("scroll", onScroll, { passive: true });
  window.addEventListener("resize", onScroll);
  update();
  /* Screenshot row: slides on its own in a loop, like a carousel.
     Copies of the pictures follow the originals so the loop has no gap. */
  var row = document.getElementById("shot-row");
  if (row && !reduce) {
    var figs = Array.prototype.slice.call(row.children);
    var firstClone = null;
    figs.forEach(function (f) {
      var c = f.cloneNode(true);
      c.setAttribute("aria-hidden", "true");
      c.querySelector("img").alt = "";
      if (!firstClone) firstClone = c;
      row.appendChild(c);
    });
    row.classList.add("auto");
    var rtl = getComputedStyle(row).direction === "rtl", dir = rtl ? -1 : 1;
    var speed = 38, acc = 0, last = 0, holdUntil = 0, hover = false, onScreen = false;
    function loopWidth() { return Math.abs(firstClone.offsetLeft - figs[0].offsetLeft); }
    function hold(ms) { holdUntil = performance.now() + ms; }
    function tick(t) {
      var dt = last ? Math.min(64, t - last) : 0; last = t;
      if (onScreen && !hover && t > holdUntil) {
        acc += speed * dt / 1000;
        var px = Math.floor(acc);
        if (px) { acc -= px; row.scrollLeft += dir * px; }
        var w = loopWidth();
        if (w && Math.abs(row.scrollLeft) >= w) row.scrollLeft -= dir * w;
      }
      requestAnimationFrame(tick);
    }
    row.addEventListener("pointerenter", function (e) { if (e.pointerType === "mouse") hover = true; });
    row.addEventListener("pointerleave", function () { hover = false; });
    row.addEventListener("pointerdown", function () { hold(4000); });
    row.addEventListener("touchstart", function () { hold(4000); }, { passive: true });
    row.addEventListener("wheel", function () { hold(3000); }, { passive: true });
    row.addEventListener("focusin", function () { hold(6000); });
    Array.prototype.forEach.call(document.querySelectorAll(".arrows button"), function (b) {
      b.addEventListener("click", function () { hold(4000); });
    });
    if ("IntersectionObserver" in window) {
      new IntersectionObserver(function (es) { onScreen = es[0].isIntersecting; }).observe(row);
    } else { onScreen = true; }
    requestAnimationFrame(tick);
  }
})();
