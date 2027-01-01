// Read the same rolling weeks as the static traces, including weeks with no commits.
const chart = document.querySelector("[data-activity]");
const slider = chart.querySelector("input");
const dates = slider.dataset.weeks.split(",");
const caption = chart.querySelector("figcaption span");
const step = Number(chart.dataset.step);
const channels = [...chart.querySelectorAll("[data-counts]")].map(row => ({
  project: row.firstElementChild.textContent,
  counts: row.dataset.counts.split(","),
  total: row.querySelector(".latest"),
  cursor: row.querySelector(".cursor"),
}));
function update() {
  const i = slider.valueAsNumber;
  const values = channels.map(({project, counts, total, cursor}) => {
    total.textContent = counts[i];
    cursor.setAttribute("x", i * step);
    return project + " " + counts[i];
  });
  caption.textContent = "Through " + dates[i];
  slider.setAttribute("aria-valuetext", [dates[i], ...values].join(", "));
}
slider.hidden = false;
slider.addEventListener("input", update);
update();
