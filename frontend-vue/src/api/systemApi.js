import { clearAuthSession, getAuthToken } from "../utils/authStorage";

const rawApiBaseUrl = import.meta.env.VITE_API_BASE_URL || "";
const apiBaseUrl = rawApiBaseUrl.replace(/\/$/, "");

function buildUrl(path, baseUrl = apiBaseUrl) {
  return baseUrl ? `${baseUrl}${path}` : path;
}

function buildQuery(params = {}) {
  const query = new URLSearchParams();

  Object.entries(params).forEach(([key, value]) => {
    if (value === undefined || value === null || value === "") {
      return;
    }
    query.set(key, String(value));
  });

  const text = query.toString();
  return text ? `?${text}` : "";
}

function emitAuthRequired() {
  if (typeof window === "undefined") {
    return;
  }

  window.dispatchEvent(new CustomEvent("auth:required"));
}

async function request(path, options = {}, baseUrl = apiBaseUrl) {
  const {
    authRedirect = true,
    headers: extraHeaders = {},
    ...fetchOptions
  } = options;

  const token = getAuthToken();
  const response = await fetch(buildUrl(path, baseUrl), {
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...extraHeaders
    },
    ...fetchOptions
  });

  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    if (response.status === 401 && authRedirect) {
      clearAuthSession();
      emitAuthRequired();
    }

    const error = new Error(data.message || data.detail || `请求失败：${response.status}`);
    error.status = response.status;
    throw error;
  }

  return data;
}

export function getAuthCaptcha(scene) {
  return request(`/api/auth/captcha?scene=${encodeURIComponent(scene)}`, {
    method: "GET",
    authRedirect: false
  });
}

export function postLogin(payload) {
  return request("/api/auth/login", {
    method: "POST",
    body: JSON.stringify(payload),
    authRedirect: false
  });
}

export function postRegister(payload) {
  return request("/api/auth/register", {
    method: "POST",
    body: JSON.stringify(payload),
    authRedirect: false
  });
}

export function postLogout() {
  return request("/api/auth/logout", {
    method: "POST"
  });
}

export function getCurrentUser() {
  return request("/api/auth/me", {
    method: "GET"
  });
}

export function getSystemHealth() {
  return request("/api/system/health", { method: "GET", authRedirect: false });
}

export function getSystemVersion() {
  return request("/api/system/version", { method: "GET", authRedirect: false });
}

export function getTestExamples(language) {
  const suffix = language ? `?language=${encodeURIComponent(language)}` : "";
  return request(`/api/system/examples/test${suffix}`, {
    method: "GET",
    authRedirect: false
  });
}

export function getTestExample(index, language) {
  const suffix = language ? `?language=${encodeURIComponent(language)}` : "";
  return request(`/api/system/examples/test/${index}${suffix}`, {
    method: "GET",
    authRedirect: false
  });
}

export function postPrediction(payload) {
  return request("/api/system/predict", {
    method: "POST",
    body: JSON.stringify(payload)
  });
}

export function postExplanation(payload) {
  return request("/api/system/explain", {
    method: "POST",
    body: JSON.stringify(payload)
  });
}

export function getMyManualReviewRequests(params = {}) {
  return request(`/api/reviews/requests${buildQuery(params)}`, {
    method: "GET"
  });
}

export function postManualReviewRequest(payload) {
  return request("/api/reviews/requests", {
    method: "POST",
    body: JSON.stringify(payload)
  });
}

export function getDetectionHistory(params = {}) {
  return request(`/api/history/detections${buildQuery(params)}`, {
    method: "GET"
  });
}

export function getDetectionHistoryDetail(taskId) {
  return request(`/api/history/detections/${taskId}`, {
    method: "GET"
  });
}

export function deleteDetectionHistory(taskId) {
  return request(`/api/history/detections/${taskId}`, {
    method: "DELETE"
  });
}

export function getAdminUsers(params = {}) {
  return request(`/api/admin/users${buildQuery(params)}`, {
    method: "GET"
  });
}

export function postAdminUserStatus(userId, payload) {
  return request(`/api/admin/users/${userId}/status`, {
    method: "POST",
    body: JSON.stringify(payload)
  });
}

export function postAdminUserRoles(userId, payload) {
  return request(`/api/admin/users/${userId}/roles`, {
    method: "POST",
    body: JSON.stringify(payload)
  });
}

export function getAdminLogs() {
  return request("/api/admin/logs", {
    method: "GET"
  });
}

export function deleteAdminLog(logId) {
  return request(`/api/admin/logs/${logId}`, {
    method: "DELETE"
  });
}

export function getAdminModels() {
  return request("/api/admin/models", {
    method: "GET"
  });
}

export function deleteAdminModel(modelVersionId) {
  return request(`/api/admin/models/${modelVersionId}`, {
    method: "DELETE"
  });
}

export function postAdminSwitchModel(payload) {
  return request("/api/admin/models/switch", {
    method: "POST",
    body: JSON.stringify(payload)
  });
}

export function getAdminTrainingJobs() {
  return request("/api/admin/training-jobs", {
    method: "GET"
  });
}

export function postAdminTrainingJob(payload) {
  return request("/api/admin/training-jobs", {
    method: "POST",
    body: JSON.stringify(payload)
  });
}

export function getAdminTrainingJobLog(jobId, params = {}) {
  return request(`/api/admin/training-jobs/${jobId}/log${buildQuery(params)}`, {
    method: "GET"
  });
}

export function getAdminManualReviewRequests(params = {}) {
  return request(`/api/admin/reviews${buildQuery(params)}`, {
    method: "GET"
  });
}

export function postAdminManualReviewClaim(reviewRequestId) {
  return request(`/api/admin/reviews/${reviewRequestId}/claim`, {
    method: "POST"
  });
}

export function postAdminManualReviewComplete(reviewRequestId, payload) {
  return request(`/api/admin/reviews/${reviewRequestId}/complete`, {
    method: "POST",
    body: JSON.stringify(payload)
  });
}
