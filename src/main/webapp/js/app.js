(() => {
  "use strict";

  const GRADIENTS = {
    DevOps: "linear-gradient(135deg,#7c5cff,#5b8cff)",
    Cloud: "linear-gradient(135deg,#0ea5e9,#22d3ee)",
    Security: "linear-gradient(135deg,#f43f5e,#f59e0b)",
    Quality: "linear-gradient(135deg,#10b981,#84cc16)",
    Programming: "linear-gradient(135deg,#f472b6,#a855f7)"
  };
  const STORAGE_KEY = "learnsphere.enrolled";
  const state = { q: "", category: "All", level: "All", timer: null };
  const $ = (id) => document.getElementById(id);

  const esc = (s) => String(s).replace(/[&<>"']/g, (c) =>
    ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const fmt = (n) => n >= 1000 ? (n / 1000).toFixed(n >= 10000 ? 0 : 1) + "k" : String(n);
  const price = (c) => c.free ? "Free" : "₹" + c.priceInr.toLocaleString("en-IN");
  const enrolled = () => new Set(JSON.parse(localStorage.getItem(STORAGE_KEY) || "[]"));

  async function getJson(url) {
    const res = await fetch(url, { headers: { Accept: "application/json" } });
    if (!res.ok) throw new Error(url + " → HTTP " + res.status);
    return res.json();
  }

  function toast(msg) {
    const t = $("toast");
    t.textContent = msg;
    t.classList.add("show");
    setTimeout(() => t.classList.remove("show"), 2200);
  }

  function updateEnrolledCount() {
    $("enrolledCount").textContent = enrolled().size;
  }

  function thumb(c) {
    return `<div class="thumb" style="background:${GRADIENTS[c.category] || GRADIENTS.DevOps}">
      <span class="tag">${esc(c.category.toUpperCase())}</span>
      ${c.free ? '<span class="tag free">FREE</span>' : ""}
      ${esc(c.icon)}</div>`;
  }

  function card(c) {
    return `<article class="card" tabindex="0" data-id="${esc(c.id)}">
      ${thumb(c)}
      <div class="card-body">
        <h3>${esc(c.title)}</h3>
        <div class="by">by ${esc(c.instructor)}</div>
        <div class="meta">
          <span><span class="star">★</span> ${c.rating}</span>
          <span>👥 ${fmt(c.learners)}</span>
          <span>⏱ ${c.durationHours}h</span>
        </div>
      </div>
      <div class="card-foot"><span class="price">${price(c)}</span><span class="lvl">${esc(c.level)}</span></div>
    </article>`;
  }

  async function loadCourses() {
    const p = new URLSearchParams({ q: state.q, category: state.category, level: state.level });
    const courses = await getJson("api/courses?" + p);
    $("grid").innerHTML = courses.map(card).join("");
    $("empty").hidden = courses.length > 0;
  }

  async function openCourse(id) {
    const c = await getJson("api/courses/" + encodeURIComponent(id));
    const isEnrolled = enrolled().has(c.id);
    $("modalBody").innerHTML = `${thumb(c)}
      <div class="modal-content">
        <h2>${esc(c.title)}</h2>
        <div class="by">by ${esc(c.instructor)} · ${esc(c.level)} · ${c.durationHours} hours ·
          <span class="star">★</span> ${c.rating} (${fmt(c.learners)} learners)</div>
        <p>${esc(c.summary)}</p>
        <h3>What you'll learn</h3>
        <ol>${c.lessons.map((l) => `<li>${esc(l)}</li>`).join("")}</ol>
        <div class="modal-actions">
          <span class="price">${price(c)}</span>
          <button class="btn ${isEnrolled ? "done" : "primary"}" id="enrollBtn" type="button">
            ${isEnrolled ? "✓ Enrolled" : "Enroll now"}</button>
        </div>
      </div>`;
    $("enrollBtn").addEventListener("click", () => {
      const set = enrolled();
      set.add(c.id);
      localStorage.setItem(STORAGE_KEY, JSON.stringify([...set]));
      updateEnrolledCount();
      $("modal").close();
      toast("🎉 You're enrolled in " + c.title);
    });
    $("modal").showModal();
  }

  async function loadStats() {
    const s = await getJson("api/stats");
    $("statCourses").textContent = s.courses;
    $("statLearners").textContent = fmt(s.learners) + "+";
    $("statInstructors").textContent = s.instructors;
    $("statRating").textContent = s.averageRating + " ★";
    $("chips").innerHTML = ["All", ...s.categories].map((name) =>
      `<button class="chip${name === state.category ? " active" : ""}" data-cat="${esc(name)}" type="button">${esc(name)}</button>`
    ).join("");
  }

  async function loadBuildInfo() {
    const el = $("build");
    try {
      const h = await getJson("health");
      el.textContent = `v${h.version} · build #${h.build} · ${h.commit} · Java ${h.java}`;
      el.classList.add("up");
    } catch (e) {
      el.textContent = "build info unavailable";
    }
  }

  function showError(e) {
    console.error(e);
    $("empty").hidden = false;
    $("empty").textContent = "Could not load courses: " + e.message;
  }

  // Events
  $("search").addEventListener("input", (e) => {
    clearTimeout(state.timer);
    state.timer = setTimeout(() => { state.q = e.target.value; loadCourses().catch(showError); }, 200);
  });
  $("level").addEventListener("change", (e) => { state.level = e.target.value; loadCourses().catch(showError); });
  $("chips").addEventListener("click", (e) => {
    const chip = e.target.closest(".chip");
    if (!chip) return;
    state.category = chip.dataset.cat;
    document.querySelectorAll(".chip").forEach((b) => b.classList.toggle("active", b === chip));
    loadCourses().catch(showError);
  });
  $("grid").addEventListener("click", (e) => {
    const c = e.target.closest(".card");
    if (c) openCourse(c.dataset.id).catch(showError);
  });
  $("grid").addEventListener("keydown", (e) => {
    const c = e.target.closest(".card");
    if (c && e.key === "Enter") openCourse(c.dataset.id).catch(showError);
  });
  $("myLearningBtn").addEventListener("click", () => {
    const n = enrolled().size;
    toast(n ? `You're enrolled in ${n} course${n > 1 ? "s" : ""}` : "You haven't enrolled in a course yet");
  });

  updateEnrolledCount();
  Promise.all([loadStats(), loadCourses(), loadBuildInfo()]).catch(showError);
})();
