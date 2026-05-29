const STORAGE_KEY = "fake-news-auth-session";

function getPersistentStorage() {
  if (typeof window === "undefined") {
    return null;
  }

  return window.localStorage;
}

function getLegacyStorage() {
  if (typeof window === "undefined") {
    return null;
  }

  return window.sessionStorage;
}

function safeParse(raw) {
  if (!raw) {
    return null;
  }

  try {
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

function migrateLegacySession() {
  const persistentStorage = getPersistentStorage();
  const legacyStorage = getLegacyStorage();

  if (!persistentStorage) {
    return null;
  }

  const persistentSession = safeParse(persistentStorage.getItem(STORAGE_KEY));
  if (persistentSession?.token) {
    return persistentSession;
  }

  const legacySession = safeParse(legacyStorage?.getItem(STORAGE_KEY));
  if (!legacySession?.token) {
    return null;
  }

  persistentStorage.setItem(STORAGE_KEY, JSON.stringify(legacySession));
  legacyStorage?.removeItem(STORAGE_KEY);
  return legacySession;
}

export function loadAuthSession() {
  const storage = getPersistentStorage();
  if (!storage) {
    return null;
  }

  return migrateLegacySession() || safeParse(storage.getItem(STORAGE_KEY));
}

export function saveAuthSession(session) {
  const storage = getPersistentStorage();
  if (!storage) {
    return;
  }

  storage.setItem(STORAGE_KEY, JSON.stringify(session));
  getLegacyStorage()?.removeItem(STORAGE_KEY);
}

export function clearAuthSession() {
  getPersistentStorage()?.removeItem(STORAGE_KEY);
  getLegacyStorage()?.removeItem(STORAGE_KEY);
}

export function getAuthToken() {
  return loadAuthSession()?.token || "";
}
