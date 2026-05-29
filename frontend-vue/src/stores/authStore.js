import { computed, reactive } from "vue";

import {
  getAuthCaptcha,
  getCurrentUser,
  postLogin,
  postLogout,
  postRegister
} from "../api/systemApi";
import {
  clearAuthSession,
  loadAuthSession,
  saveAuthSession
} from "../utils/authStorage";

const state = reactive({
  ready: false,
  loading: false,
  submitting: false,
  token: "",
  expireAt: "",
  user: null,
  activeTab: "login",
  captcha: {
    captchaKey: "",
    imageDataUrl: "",
    scene: "LOGIN",
    expireAt: ""
  }
});

let initializePromise = null;
let validatedToken = "";

function applySession(session) {
  state.token = session?.token || "";
  state.expireAt = session?.expire_at || session?.expireAt || "";
  state.user = session?.user || null;
}

function persistSession(session) {
  const stored = {
    token: session.token,
    expireAt: session.expire_at || session.expireAt || "",
    user: session.user || null
  };

  saveAuthSession(stored);
  applySession(stored);
}

function clearSession() {
  clearAuthSession();
  applySession(null);
  state.ready = false;
  validatedToken = "";
}

function hydrate() {
  if (state.ready) {
    return state.user;
  }

  const session = loadAuthSession();
  applySession(session);
  state.ready = true;

  if (!session?.token) {
    validatedToken = "";
  }

  return state.user;
}

async function initialize(options = {}) {
  const { validate = true, force = false } = options;

  hydrate();

  if (!validate || !state.token) {
    return state.user;
  }

  if (!force && validatedToken === state.token) {
    return state.user;
  }

  if (initializePromise) {
    return initializePromise;
  }

  state.loading = true;
  initializePromise = (async () => {
    try {
      const user = await getCurrentUser();
      state.user = user;
      validatedToken = state.token;
      saveAuthSession({
        token: state.token,
        expireAt: state.expireAt,
        user
      });
      return user;
    } catch (error) {
      if (error?.status === 401) {
        clearSession();
        return null;
      }

      return state.user;
    } finally {
      state.loading = false;
      initializePromise = null;
    }
  })();

  return initializePromise;
}

async function refreshCaptcha(scene = "LOGIN") {
  const response = await getAuthCaptcha(scene);
  state.captcha = {
    captchaKey: response.captcha_key,
    imageDataUrl: response.image_data_url,
    scene: response.scene,
    expireAt: response.expire_at
  };
  return response;
}

async function ensureCaptchaForCurrentTab() {
  const scene = state.activeTab === "register" ? "REGISTER" : "LOGIN";
  if (!state.captcha.captchaKey || state.captcha.scene !== scene) {
    await refreshCaptcha(scene);
  }
}

async function login(payload) {
  state.submitting = true;
  try {
    const response = await postLogin(payload);
    persistSession(response);
    state.ready = true;
    validatedToken = response.token || "";
    return response;
  } finally {
    state.submitting = false;
  }
}

async function register(payload) {
  state.submitting = true;
  try {
    const response = await postRegister(payload);
    persistSession(response);
    state.ready = true;
    validatedToken = response.token || "";
    return response;
  } finally {
    state.submitting = false;
  }
}

async function logout(options = {}) {
  const { remote = true } = options;

  try {
    if (remote && state.token) {
      await postLogout();
    }
  } catch {
  } finally {
    clearSession();
  }
}

function setActiveTab(tab) {
  state.activeTab = tab === "register" ? "register" : "login";
}

const isAuthenticated = computed(() => Boolean(state.token && state.user));
const displayName = computed(() => state.user?.display_name || state.user?.displayName || state.user?.username || "");
const roles = computed(() => Array.isArray(state.user?.roles) ? state.user.roles : []);
const isAdmin = computed(() => roles.value.includes("ADMIN") || roles.value.includes("SUPER_ADMIN"));

export function useAuthStore() {
  return {
    state,
    isAuthenticated,
    displayName,
    roles,
    isAdmin,
    hydrate,
    initialize,
    refreshCaptcha,
    ensureCaptchaForCurrentTab,
    login,
    register,
    logout,
    setActiveTab,
    clearSession
  };
}
