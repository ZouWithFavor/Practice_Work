const SAMPLE_REQUEST = {
    event_id: "demo_event_001",
    source_post: {
        id_str: "10001",
        text: "Breaking: unverified claim is spreading quickly on social media.",
        created_at: "Wed Jan 07 12:13:01 +0000 2015",
        user: {
            screen_name: "source_account",
            name: "Source Account",
            description: "news watcher",
            followers_count: 1200,
            friends_count: 300,
            statuses_count: 4500,
            verified: false,
            geo_enabled: false,
            created_at: "Sun Jul 26 12:40:25 +0000 2009"
        }
    },
    propagation_posts: [
        {
            id_str: "10002",
            text: "Is this true? I am seeing it everywhere.",
            created_at: "Wed Jan 07 12:20:01 +0000 2015",
            in_reply_to_status_id_str: "10001",
            user: {
                screen_name: "user_a",
                name: "User A",
                description: "observer",
                followers_count: 80,
                friends_count: 120,
                statuses_count: 800,
                verified: false,
                geo_enabled: false,
                created_at: "Mon Jul 07 02:26:03 +0000 2014"
            }
        },
        {
            id_str: "10003",
            text: "Please verify before sharing this.",
            created_at: "Wed Jan 07 12:32:01 +0000 2015",
            in_reply_to_status_id_str: "10002",
            user: {
                screen_name: "user_b",
                name: "User B",
                description: "fact checker",
                followers_count: 300,
                friends_count: 180,
                statuses_count: 2600,
                verified: false,
                geo_enabled: true,
                created_at: "Thu Apr 16 19:42:07 +0000 2009"
            }
        }
    ],
    top_k: 5
};

const PAGE_META = {
    overview: {
        title: "Overview",
        description: "Inspect service health and artifact metadata before entering or importing event data."
    },
    event: {
        title: "Event Input",
        description: "Edit the event id, source post, and source-account metadata used to anchor the propagation tree."
    },
    propagation: {
        title: "Propagation",
        description: "Add or revise replies and reposts without mixing them into the source-post editor."
    },
    json: {
        title: "JSON Studio",
        description: "Import a structured payload and inspect the exact request body sent to the backend."
    },
    results: {
        title: "Results",
        description: "Review the predicted label, confidence, raw response, and explainable attention output."
    }
};

const refs = {};
const PREVIEW_DEBOUNCE_MS = 250;
let activePage = "overview";
let requestPreviewTimerId = 0;

document.addEventListener("DOMContentLoaded", () => {
    captureRefs();
    bindEvents();
    populateForm(SAMPLE_REQUEST);
    switchPage(activePage);
    scheduleInitialStatusRefresh();
});

function captureRefs() {
    refs.eventId = document.getElementById("event-id");
    refs.topK = document.getElementById("top-k");
    refs.sourceId = document.getElementById("source-id");
    refs.sourceCreatedAt = document.getElementById("source-created-at");
    refs.sourceText = document.getElementById("source-text");
    refs.sourceUserScreenName = document.getElementById("source-user-screen-name");
    refs.sourceUserName = document.getElementById("source-user-name");
    refs.sourceUserDescription = document.getElementById("source-user-description");
    refs.sourceUserFollowers = document.getElementById("source-user-followers");
    refs.sourceUserFriends = document.getElementById("source-user-friends");
    refs.sourceUserStatuses = document.getElementById("source-user-statuses");
    refs.sourceUserVerified = document.getElementById("source-user-verified");
    refs.sourceUserGeoEnabled = document.getElementById("source-user-geo-enabled");
    refs.sourceUserCreatedAt = document.getElementById("source-user-created-at");
    refs.propagationList = document.getElementById("propagation-list");
    refs.jsonImport = document.getElementById("json-import");
    refs.requestPreview = document.getElementById("request-preview");
    refs.responsePreview = document.getElementById("response-preview");
    refs.messageBanner = document.getElementById("message-banner");
    refs.gatewayStatus = document.getElementById("gateway-status");
    refs.gatewayDetail = document.getElementById("gateway-detail");
    refs.modelStatus = document.getElementById("model-status");
    refs.modelDetail = document.getElementById("model-detail");
    refs.artifactName = document.getElementById("artifact-name");
    refs.artifactDetail = document.getElementById("artifact-detail");
    refs.windowStatus = document.getElementById("window-status");
    refs.windowDetail = document.getElementById("window-detail");
    refs.resultLabel = document.getElementById("result-label");
    refs.resultConfidence = document.getElementById("result-confidence");
    refs.resultEventId = document.getElementById("result-event-id");
    refs.probabilityList = document.getElementById("probability-list");
    refs.topWordsBody = document.getElementById("top-words-body");
    refs.topNodesBody = document.getElementById("top-nodes-body");
    refs.template = document.getElementById("propagation-template");
    refs.predictButton = document.getElementById("predict-btn");
    refs.explainButton = document.getElementById("explain-btn");
    refs.pageTitle = document.getElementById("page-title");
    refs.pageDescription = document.getElementById("page-description");
    refs.navLinks = Array.from(document.querySelectorAll("[data-page-target]"));
    refs.pageSections = Array.from(document.querySelectorAll("[data-page]"));
}

function bindEvents() {
    document.getElementById("load-example-btn").addEventListener("click", () => {
        populateForm(SAMPLE_REQUEST);
        switchPage("event");
        setMessage("Sample request loaded.", "success");
    });

    document.getElementById("reset-form-btn").addEventListener("click", resetForm);
    document.getElementById("refresh-status-btn").addEventListener("click", refreshStatus);
    document.getElementById("add-propagation-btn").addEventListener("click", () => {
        appendPropagationCard();
        switchPage("propagation");
        scheduleRequestPreviewUpdate({ immediate: true });
    });
    document.getElementById("import-json-btn").addEventListener("click", importJsonToForm);
    refs.predictButton.addEventListener("click", () => submitPrediction("predict"));
    refs.explainButton.addEventListener("click", () => submitPrediction("explain"));

    for (const navLink of refs.navLinks) {
        navLink.addEventListener("click", () => {
            switchPage(navLink.dataset.pageTarget);
        });
    }

    document.body.addEventListener("input", event => {
        if (shouldAutoRefreshPreview(event.target)) {
            scheduleRequestPreviewUpdate();
        }
    });

    document.body.addEventListener("change", event => {
        if (shouldAutoRefreshPreview(event.target)) {
            scheduleRequestPreviewUpdate({ immediate: true });
        }
    });
}

function switchPage(pageKey) {
    if (!PAGE_META[pageKey]) {
        return;
    }

    activePage = pageKey;

    for (const navLink of refs.navLinks) {
        const isActive = navLink.dataset.pageTarget === pageKey;
        navLink.classList.toggle("is-active", isActive);
        navLink.setAttribute("aria-current", isActive ? "page" : "false");
    }

    for (const section of refs.pageSections) {
        const isActive = section.dataset.page === pageKey;
        section.classList.toggle("is-active", isActive);
        section.hidden = !isActive;
    }

    refs.pageTitle.textContent = PAGE_META[pageKey].title;
    refs.pageDescription.textContent = PAGE_META[pageKey].description;
}

function resetForm() {
    refs.eventId.value = "";
    refs.topK.value = 5;
    setSourcePost({});
    refs.propagationList.innerHTML = "";
    refs.jsonImport.value = "";
    clearResult();
    scheduleRequestPreviewUpdate({ immediate: true });
    switchPage("event");
    setMessage("Form cleared.", "neutral");
}

function populateForm(payload) {
    refs.eventId.value = payload.event_id || "";
    refs.topK.value = payload.top_k || 5;
    setSourcePost(payload.source_post || {});
    refs.propagationList.innerHTML = "";
    (payload.propagation_posts || []).forEach(post => appendPropagationCard(post));
    refs.jsonImport.value = JSON.stringify(payload, null, 2);
    scheduleRequestPreviewUpdate({ immediate: true });
    clearResult();
}

function setSourcePost(post) {
    const user = post.user || {};
    refs.sourceId.value = post.id_str || post.id || "";
    refs.sourceCreatedAt.value = post.created_at || "";
    refs.sourceText.value = post.text || "";
    refs.sourceUserScreenName.value = user.screen_name || "";
    refs.sourceUserName.value = user.name || "";
    refs.sourceUserDescription.value = user.description || "";
    refs.sourceUserFollowers.value = user.followers_count || 0;
    refs.sourceUserFriends.value = user.friends_count || 0;
    refs.sourceUserStatuses.value = user.statuses_count || 0;
    refs.sourceUserVerified.checked = Boolean(user.verified);
    refs.sourceUserGeoEnabled.checked = Boolean(user.geo_enabled);
    refs.sourceUserCreatedAt.value = user.created_at || "";
}

function appendPropagationCard(post = {}) {
    const fragment = refs.template.content.cloneNode(true);
    const card = fragment.querySelector(".propagation-card");
    const user = post.user || {};

    card.querySelector('[data-field="id_str"]').value = post.id_str || post.id || "";
    card.querySelector('[data-field="in_reply_to_status_id_str"]').value = post.in_reply_to_status_id_str || post.in_reply_to_status_id || "";
    card.querySelector('[data-field="created_at"]').value = post.created_at || "";
    card.querySelector('[data-field="text"]').value = post.text || "";
    card.querySelector('[data-user-field="screen_name"]').value = user.screen_name || "";
    card.querySelector('[data-user-field="name"]').value = user.name || "";
    card.querySelector('[data-user-field="description"]').value = user.description || "";
    card.querySelector('[data-user-field="followers_count"]').value = user.followers_count || 0;
    card.querySelector('[data-user-field="friends_count"]').value = user.friends_count || 0;
    card.querySelector('[data-user-field="statuses_count"]').value = user.statuses_count || 0;
    card.querySelector('[data-user-field="verified"]').checked = Boolean(user.verified);
    card.querySelector('[data-user-field="geo_enabled"]').checked = Boolean(user.geo_enabled);
    card.querySelector('[data-user-field="created_at"]').value = user.created_at || "";

    card.querySelector(".remove-button").addEventListener("click", () => {
        card.remove();
        scheduleRequestPreviewUpdate({ immediate: true });
    });

    refs.propagationList.appendChild(fragment);
}

function importJsonToForm() {
    const raw = refs.jsonImport.value.trim();
    if (!raw) {
        setMessage("Paste request JSON first.", "error");
        return;
    }

    try {
        const payload = JSON.parse(raw);
        populateForm(payload);
        switchPage("event");
        setMessage("JSON imported into the form.", "success");
    } catch (error) {
        setMessage(`Invalid JSON: ${error.message}`, "error");
    }
}

function buildPayload() {
    return {
        event_id: normalizeEmpty(refs.eventId.value),
        source_post: {
            id_str: normalizeEmpty(refs.sourceId.value),
            text: refs.sourceText.value.trim(),
            created_at: normalizeEmpty(refs.sourceCreatedAt.value),
            user: {
                screen_name: normalizeEmpty(refs.sourceUserScreenName.value),
                name: normalizeEmpty(refs.sourceUserName.value),
                description: normalizeEmpty(refs.sourceUserDescription.value),
                followers_count: toInt(refs.sourceUserFollowers.value),
                friends_count: toInt(refs.sourceUserFriends.value),
                statuses_count: toInt(refs.sourceUserStatuses.value),
                verified: refs.sourceUserVerified.checked,
                geo_enabled: refs.sourceUserGeoEnabled.checked,
                created_at: normalizeEmpty(refs.sourceUserCreatedAt.value)
            }
        },
        propagation_posts: Array.from(refs.propagationList.querySelectorAll(".propagation-card")).map(card => buildPropagationPost(card)),
        top_k: Math.max(1, toInt(refs.topK.value, 5))
    };
}

function buildPropagationPost(card) {
    return {
        id_str: getFieldValue(card, "id_str"),
        text: getFieldValue(card, "text") || "",
        created_at: getFieldValue(card, "created_at"),
        in_reply_to_status_id_str: getFieldValue(card, "in_reply_to_status_id_str"),
        user: {
            screen_name: getUserFieldValue(card, "screen_name"),
            name: getUserFieldValue(card, "name"),
            description: getUserFieldValue(card, "description"),
            followers_count: toInt(getUserFieldValue(card, "followers_count")),
            friends_count: toInt(getUserFieldValue(card, "friends_count")),
            statuses_count: toInt(getUserFieldValue(card, "statuses_count")),
            verified: Boolean(card.querySelector('[data-user-field="verified"]').checked),
            geo_enabled: Boolean(card.querySelector('[data-user-field="geo_enabled"]').checked),
            created_at: getUserFieldValue(card, "created_at")
        }
    };
}

function getFieldValue(card, fieldName) {
    return normalizeEmpty(card.querySelector(`[data-field="${fieldName}"]`).value);
}

function getUserFieldValue(card, fieldName) {
    return normalizeEmpty(card.querySelector(`[data-user-field="${fieldName}"]`).value);
}

function normalizeEmpty(value) {
    const next = String(value || "").trim();
    return next ? next : null;
}

function toInt(value, fallback = 0) {
    const parsed = Number.parseInt(value, 10);
    return Number.isFinite(parsed) ? parsed : fallback;
}

function scheduleInitialStatusRefresh() {
    if ("requestIdleCallback" in window) {
        window.requestIdleCallback(() => refreshStatus(), { timeout: 1000 });
        return;
    }

    window.setTimeout(refreshStatus, 150);
}

function shouldAutoRefreshPreview(target) {
    if (!target) {
        return false;
    }

    if (target === refs.jsonImport || target === refs.requestPreview || target === refs.responsePreview) {
        return false;
    }

    return Boolean(target.closest(".field") || target.closest(".checkbox-field"));
}

function scheduleRequestPreviewUpdate({ immediate = false } = {}) {
    if (requestPreviewTimerId) {
        window.clearTimeout(requestPreviewTimerId);
        requestPreviewTimerId = 0;
    }

    if (immediate) {
        updateRequestPreview();
        return;
    }

    requestPreviewTimerId = window.setTimeout(() => {
        requestPreviewTimerId = 0;
        updateRequestPreview();
    }, PREVIEW_DEBOUNCE_MS);
}

function renderRequestPreview(payload) {
    const nextPreview = JSON.stringify(payload, null, 2);
    if (refs.requestPreview.value !== nextPreview) {
        refs.requestPreview.value = nextPreview;
    }
}

function updateRequestPreview() {
    renderRequestPreview(buildPayload());
}

async function refreshStatus() {
    setStatus(refs.gatewayStatus, refs.gatewayDetail, "Checking", "Requesting /api/system/health", "status-pending");
    setStatus(refs.modelStatus, refs.modelDetail, "Checking", "Requesting model status", "status-pending");

    try {
        const [healthResponse, versionResponse] = await Promise.all([
            fetch("/api/system/health"),
            fetch("/api/system/version")
        ]);

        if (!healthResponse.ok) {
            throw new Error(`Health check failed: ${healthResponse.status}`);
        }
        if (!versionResponse.ok) {
            throw new Error(`Version request failed: ${versionResponse.status}`);
        }

        const health = await healthResponse.json();
        const version = await versionResponse.json();

        setStatus(refs.gatewayStatus, refs.gatewayDetail, "Online", "Java gateway is available", "status-ok");
        setStatus(
            refs.modelStatus,
            refs.modelDetail,
            health.status || "Online",
            `source_length=${health.source_length ?? "-"}, user_length=${health.user_length ?? "-"}`,
            health.status === "ok" ? "status-ok" : "status-error"
        );
        refs.artifactName.textContent = shortArtifactName(health.artifact_path || version.artifact_path);
        refs.artifactName.className = "status-value status-muted";
        refs.artifactDetail.textContent = health.artifact_path || version.artifact_path || "Artifact path not returned";
        refs.windowStatus.textContent = `Top-${refs.topK.value || 5}`;
        refs.windowStatus.className = "status-value status-muted";
        refs.windowDetail.textContent = `service=${version.service || "gcan-serving"}`;
        setMessage("System status refreshed.", "success");
    } catch (error) {
        setStatus(refs.gatewayStatus, refs.gatewayDetail, "Offline", error.message, "status-error");
        setStatus(refs.modelStatus, refs.modelDetail, "Unknown", "Model status could not be confirmed", "status-error");
        refs.artifactName.textContent = "Unavailable";
        refs.artifactName.className = "status-value status-error";
        refs.artifactDetail.textContent = "Start the local services first.";
        setMessage(`Status refresh failed: ${error.message}`, "error");
    }
}

function setStatus(statusElement, detailElement, value, detail, className) {
    statusElement.textContent = value;
    statusElement.className = `status-value ${className}`;
    detailElement.textContent = detail;
}

function shortArtifactName(path) {
    if (!path) {
        return "Not loaded";
    }
    const parts = path.split(/[\\/]/);
    return parts[parts.length - 1];
}

async function submitPrediction(mode) {
    const payload = buildPayload();
    refs.jsonImport.value = JSON.stringify(payload, null, 2);
    renderRequestPreview(payload);

    if (!payload.source_post.text) {
        switchPage("event");
        setMessage("Source post text is required.", "error");
        return;
    }

    const endpoint = mode === "explain" ? "/api/system/explain" : "/api/system/predict";
    const loadingMessage = mode === "explain" ? "Running prediction and explanation..." : "Running prediction...";
    const successMessage = mode === "explain" ? "Explanation is ready." : "Prediction completed.";

    setMessage(loadingMessage, "neutral");
    setSubmissionPending(true);

    try {
        const response = await fetch(endpoint, {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify(payload)
        });

        const body = await response.json().catch(() => ({}));
        if (!response.ok) {
            throw new Error(body.message || body.detail || `Request failed: ${response.status}`);
        }

        renderPrediction(body);
        refs.responsePreview.value = JSON.stringify(body, null, 2);
        switchPage("results");
        setMessage(successMessage, "success");
    } catch (error) {
        clearResult();
        switchPage("results");
        setMessage(`Request failed: ${error.message}`, "error");
    } finally {
        setSubmissionPending(false);
    }
}

function renderPrediction(result) {
    refs.resultLabel.textContent = result.label || "-";
    refs.resultConfidence.textContent = formatPercent(result.confidence);
    refs.resultEventId.textContent = result.event_id || "-";
    refs.windowStatus.textContent = `Top-${result.explanation?.top_k || refs.topK.value || 5}`;
    refs.windowDetail.textContent = `returned_nodes=${result.explanation?.total_nodes ?? payloadNodeCount()}`;

    renderProbabilities(result.probabilities || {});
    renderTopWords(result.explanation?.top_words || []);
    renderTopNodes(result.explanation?.top_nodes || []);
}

function payloadNodeCount() {
    return refs.propagationList.querySelectorAll(".propagation-card").length + (refs.sourceText.value.trim() ? 1 : 0);
}

function clearResult() {
    refs.resultLabel.textContent = "-";
    refs.resultConfidence.textContent = "-";
    refs.resultEventId.textContent = "-";
    refs.responsePreview.value = "";
    renderProbabilities({});
    renderTopWords([]);
    renderTopNodes([]);
}

function renderProbabilities(probabilities) {
    const entries = Object.entries(probabilities);
    if (!entries.length) {
        refs.probabilityList.innerHTML = '<div class="empty-cell">No probabilities yet</div>';
        return;
    }

    refs.probabilityList.innerHTML = entries.map(([label, value]) => {
        const percent = Math.max(0, Math.min(100, Number(value || 0) * 100));
        return `
            <div class="probability-item">
                <div class="probability-head">
                    <strong>${escapeHtml(label)}</strong>
                    <span>${percent.toFixed(2)}%</span>
                </div>
                <div class="probability-bar">
                    <div class="probability-fill" style="width:${percent}%"></div>
                </div>
            </div>
        `;
    }).join("");
}

function renderTopWords(words) {
    if (!words.length) {
        refs.topWordsBody.innerHTML = '<tr><td colspan="4" class="empty-cell">No explanation output</td></tr>';
        return;
    }

    refs.topWordsBody.innerHTML = words.map(word => `
        <tr>
            <td>${escapeHtml(word.rank ?? "-")}</td>
            <td>${escapeHtml(word.token ?? "-")}</td>
            <td>${escapeHtml(word.position ?? "-")}</td>
            <td>${formatScore(word.attention)}</td>
        </tr>
    `).join("");
}

function renderTopNodes(nodes) {
    if (!nodes.length) {
        refs.topNodesBody.innerHTML = '<tr><td colspan="5" class="empty-cell">No explanation output</td></tr>';
        return;
    }

    refs.topNodesBody.innerHTML = nodes.map(node => `
        <tr>
            <td>${escapeHtml(node.rank ?? "-")}</td>
            <td>${escapeHtml(node.screen_name ?? "-")}</td>
            <td>${escapeHtml(node.path_length ?? "-")}</td>
            <td>${formatScore(node.attention)}</td>
            <td>${escapeHtml(node.post_preview ?? "-")}</td>
        </tr>
    `).join("");
}

function formatPercent(value) {
    if (typeof value !== "number") {
        return "-";
    }
    return `${(value * 100).toFixed(2)}%`;
}

function formatScore(value) {
    if (typeof value !== "number") {
        return "-";
    }
    return value.toFixed(4);
}

function escapeHtml(value) {
    return String(value)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}

function setMessage(text, type) {
    refs.messageBanner.textContent = text;
    refs.messageBanner.className = `message-banner ${type}`;
}

function setSubmissionPending(isPending) {
    refs.predictButton.disabled = isPending;
    refs.explainButton.disabled = isPending;
}
