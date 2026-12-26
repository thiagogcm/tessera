// Read the same rolling weeks as the static traces, including weeks with no commits.
const chart = document.querySelector("[data-activity]");
const slider = chart.querySelector("input");
const dates = slider.dataset.weeks.split(",");
const channels = [...chart.querySelectorAll("[data-counts]")];
function update() {
  const i = slider.valueAsNumber;
  const values = channels.map(row => {
    const count = row.dataset.counts.split(",")[i];
    row.querySelector(".latest").textContent = count;
    row.querySelector(".cursor").setAttribute("x", i * chart.dataset.step);
    return row.firstElementChild.textContent + " " + count;
  });
  chart.querySelector("figcaption span").textContent = "Through " + dates[i];
  slider.setAttribute("aria-valuetext", [dates[i], ...values].join(", "));
}
slider.hidden = false;
slider.addEventListener("input", update);
update();
