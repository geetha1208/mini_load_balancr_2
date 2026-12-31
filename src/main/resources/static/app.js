const form = document.querySelector("#backend-form");
const rows = document.querySelector("#backend-rows");
const message = document.querySelector("#form-message");
const addButton = form.querySelector("button");

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, (character) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  })[character]);
}

async function loadBackends() {
  try {
    const response = await fetch("/api/backends");
    if (!response.ok) throw new Error(`Could not load backends (${response.status})`);
    const backends = await response.json();
    document.querySelector("#total-count").textContent = backends.length;
    document.querySelector("#healthy-count").textContent = backends.filter((backend) => backend.healthy).length;
    document.querySelector("#request-count").textContent = backends
      .reduce((total, backend) => total + backend.successfulRequests + backend.failedRequests, 0).toLocaleString();
    document.querySelector("#table-count").textContent = backends.length;

    if (backends.length === 0) {
      rows.innerHTML = '<tr><td class="empty-state" colspan="5">No backends yet. Add one above to start routing traffic.</td></tr>';
      return;
    }

    rows.innerHTML = backends.map((backend) => `
      <tr>
        <td>
          <div class="backend-name">${escapeHtml(backend.name)}</div>
          <div class="backend-url" title="${escapeHtml(backend.baseUrl)}">${escapeHtml(backend.baseUrl)}</div>
        </td>
        <td><span class="status ${backend.healthy ? "healthy" : "unhealthy"}">${backend.healthy ? "Healthy" : "Unhealthy"}</span></td>
        <td class="number-cell success">${backend.successfulRequests.toLocaleString()}</td>
        <td class="number-cell failure">${backend.failedRequests.toLocaleString()}</td>
        <td><button class="remove-button" type="button" data-remove="${escapeHtml(backend.id)}" aria-label="Remove ${escapeHtml(backend.name)}">Remove</button></td>
      </tr>
    `).join("");
  } catch (error) {
    rows.innerHTML = `<tr><td class="empty-state" colspan="5">${escapeHtml(error.message)}</td></tr>`;
  }
}

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  message.classList.remove("error");
  message.textContent = "";
  addButton.disabled = true;
  try {
    const response = await fetch("/api/backends", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        name: form.elements.name.value,
        baseUrl: form.elements.baseUrl.value
      })
    });
    const result = await response.json();
    if (!response.ok) throw new Error(result.detail || result.message || "Could not register backend");
    form.reset();
    message.textContent = "Backend registered. Health will be checked automatically.";
    await loadBackends();
  } catch (error) {
    message.classList.add("error");
    message.textContent = error.message;
  } finally {
    addButton.disabled = false;
  }
});

rows.addEventListener("click", async (event) => {
  const button = event.target.closest("[data-remove]");
  if (!button) return;
  button.disabled = true;
  try {
    const response = await fetch(`/api/backends/${encodeURIComponent(button.dataset.remove)}`, { method: "DELETE" });
    if (!response.ok) throw new Error(`Could not remove backend (${response.status})`);
    await loadBackends();
  } catch (error) {
    button.disabled = false;
    message.classList.add("error");
    message.textContent = error.message;
  }
});

loadBackends();
window.setInterval(loadBackends, 5000);
