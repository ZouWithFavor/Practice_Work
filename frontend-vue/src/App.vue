<script setup>
import { KeepAlive, computed, onMounted, onUnmounted, ref, watch } from "vue";
import { RouterView, useRoute, useRouter } from "vue-router";

import { navigationItems } from "./router";
import { useAuthStore } from "./stores/authStore";
import { useConsoleStore } from "./stores/consoleStore";

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const store = useConsoleStore();
const initializedToken = ref("");

const isAuthLayout = computed(() => route.meta.layout === "auth");
const isAdminPage = computed(() => route.name === "admin");

const visibleNavigationItems = computed(() => {
  return navigationItems.filter(item => !item.requiresAdmin || auth.isAdmin.value);
});

const currentPage = computed(() => {
  return navigationItems.find(item => item.key === String(route.name || "overview"))
    || visibleNavigationItems.value[0]
    || navigationItems[0];
});

const currentUserName = computed(() => auth.displayName.value || "未登录用户");
const currentUserRole = computed(() => auth.isAdmin.value ? "管理员" : "普通用户");

const compactSignal = computed(() => {
  if (store.resultAvailable.value) {
    return store.state.result.label || "检测完成";
  }

  if (store.eventReady.value) {
    return "事件已就绪";
  }

  return "等待录入";
});

const gatewayTone = computed(() => {
  const value = String(store.state.status.gatewayValue || "");
  return value.includes("连接") || value.includes("就绪") ? "is-online" : "is-pending";
});

function navigateTo(item) {
  if (item.requiresAdmin && typeof window !== "undefined") {
    const target = router.resolve({ name: item.key }).href;
    window.open(target, "_blank", "noopener,noreferrer");
    return;
  }

  router.push({ name: item.key });
}

async function handleLogout() {
  await auth.logout();
  router.replace({ name: "login" });
}

function handleAuthRequired() {
  const redirect = route.meta.requiresAuth ? route.fullPath : "/";
  auth.logout({ remote: false });
  router.replace({
    name: "login",
    query: {
      redirect
    }
  });
}

watch(
  () => ({
    isAuthenticated: auth.isAuthenticated.value,
    token: auth.state.token
  }),
  ({ isAuthenticated, token }) => {
    if (!isAuthenticated || !token) {
      initializedToken.value = "";
      return;
    }

    if (initializedToken.value === token) {
      return;
    }

    initializedToken.value = token;
    store.initialize();
    scheduleStatusRefresh();
  },
  { immediate: true }
);

function scheduleStatusRefresh() {
  const refresh = () => {
    void store.refreshStatus().catch(() => {});
  };

  if (typeof window === "undefined") {
    refresh();
    return;
  }

  if ("requestIdleCallback" in window) {
    window.requestIdleCallback(refresh, { timeout: 800 });
    return;
  }

  window.setTimeout(refresh, 0);
}

onMounted(() => {
  window.addEventListener("auth:required", handleAuthRequired);

  if (auth.state.token) {
    void auth.initialize({ validate: true }).catch(() => {});
  }
});

onUnmounted(() => {
  window.removeEventListener("auth:required", handleAuthRequired);
});
</script>

<template>
  <RouterView v-if="isAuthLayout" />

  <div v-else class="site-shell app-shell" :class="{ 'admin-document-shell': isAdminPage }">
    <aside v-if="!isAdminPage" class="signal-sidebar app-sidebar">
      <section class="signal-brand app-brand">
        <p class="hero-kicker">基于传播结构建模的虚假新闻检测系统</p>
        <h1>系统主页</h1>
        <div class="sidebar-meta compact-meta">
          <span>{{ currentUserName }}</span>
          <span>{{ currentUserRole }}</span>
          <span>{{ compactSignal }}</span>
        </div>
      </section>

      <div class="sidebar-nav-shell">
        <nav class="sidebar-nav" aria-label="主导航">
          <button
            v-for="item in visibleNavigationItems"
            :key="item.key"
            class="sidebar-nav-link"
            :class="{ 'is-active': currentPage.key === item.key }"
            type="button"
            @click="navigateTo(item)"
          >
            <span class="sidebar-nav-index">{{ item.index }}</span>
            <span class="sidebar-nav-copy">
              <strong>{{ item.title }}</strong>
              <small>{{ item.summary }}</small>
            </span>
          </button>
        </nav>
      </div>
    </aside>

    <div class="workspace-shell">
      <header class="workspace-topbar">
        <div class="workspace-topbar-copy">
          <p class="page-kicker">{{ currentPage.index }} / {{ currentPage.title }}</p>
          <h2>{{ currentPage.summary }}</h2>
          <p>{{ currentPage.description }}</p>
        </div>

        <div class="workspace-topbar-meta">
          <span class="system-state" :class="gatewayTone">
            <i class="state-dot"></i>
            {{ store.state.status.gatewayValue }}
          </span>
          <span>重点 {{ store.state.topK || 5 }} 条</span>
          <span>{{ store.state.eventId || store.state.result.eventId || "未命名事件" }}</span>
          <button class="topbar-logout-button" type="button" @click="handleLogout">
            退出登录
          </button>
        </div>
      </header>

      <main class="workspace-panel workspace-scroll-panel">
        <RouterView v-slot="{ Component }">
          <KeepAlive include="OverviewView,EventInputView,ResultsView,AnalysisView,HistoryView,MyReviewRequestsView">
            <component :is="Component" />
          </KeepAlive>
        </RouterView>
      </main>
    </div>
  </div>
</template>
