import { createRouter, createWebHistory } from "vue-router";

import { useAuthStore } from "../stores/authStore";

const viewModules = import.meta.glob("../views/*.vue");

const OverviewView = viewModules["../views/OverviewView.vue"];
const EventInputView = viewModules["../views/EventInputView.vue"];
const ResultsView = viewModules["../views/ResultsView.vue"];
const AnalysisView = viewModules["../views/AnalysisView.vue"];
const HistoryView = viewModules["../views/HistoryView.vue"];
const MyReviewRequestsView = viewModules["../views/MyReviewRequestsView.vue"];
const AdminConsoleView = viewModules["../views/AdminConsoleView.vue"];
const LoginView = viewModules["../views/LoginView.vue"];

export const navigationItems = [
  {
    key: "overview",
    path: "/",
    index: "01",
    title: "总览",
    summary: "Overview",
    description: "集中查看服务状态、当前事件、传播节点和下一步工作入口",
    component: OverviewView
  },
  {
    key: "event",
    path: "/event",
    index: "02",
    title: "事件录入",
    summary: "News Entry",
    description: "录入原始内容、来源账号和传播节点，为传播结构模型提供完整上下文",
    component: EventInputView
  },
  {
    key: "results",
    path: "/results",
    index: "03",
    title: "检测结果",
    summary: "Detection Results",
    description: "优先呈现真假判定、模型置信度、关键词和重点传播节点",
    component: ResultsView
  },
  {
    key: "analysis",
    path: "/analysis",
    index: "04",
    title: "深度分析",
    summary: "Deep Analysis",
    description: "通过节点投影、传播路径和注意力权重理解事件扩散方式",
    component: AnalysisView
  },
  {
    key: "history",
    path: "/history",
    index: "05",
    title: "历史记录",
    summary: "History",
    description: "检索已保存的检测任务，恢复结果、分析和人工复核上下文",
    component: HistoryView
  },
  {
    key: "my-reviews",
    path: "/my-reviews",
    index: "06",
    title: "我的申请",
    summary: "My Applications",
    description: "跟踪自己提交的人工复核申请，查看处理状态、最终判定和复核意见",
    component: MyReviewRequestsView
  },
  {
    key: "admin",
    path: "/admin",
    index: "07",
    title: "管理后台",
    summary: "Admin Dashboard",
    description: "集中处理用户权限、模型切换、训练任务、人工复核和系统日志",
    component: AdminConsoleView,
    requiresAdmin: true
  }
];

const routes = [
  {
    path: "/login",
    name: "login",
    component: LoginView,
    meta: {
      title: "登录",
      layout: "auth"
    }
  },
  ...navigationItems.map(item => ({
    path: item.path,
    name: item.key,
    component: item.component,
    meta: {
      requiresAuth: true,
      requiresAdmin: Boolean(item.requiresAdmin),
      index: item.index,
      title: item.title,
      summary: item.summary,
      description: item.description
    }
  })),
  {
    path: "/:pathMatch(.*)*",
    redirect: "/"
  }
];

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior() {
    return {
      left: 0,
      top: 0
    };
  }
});

router.beforeEach(to => {
  const auth = useAuthStore();
  auth.hydrate();

  if (to.meta.requiresAuth && !auth.isAuthenticated.value) {
    return {
      name: "login",
      query: {
        redirect: to.fullPath
      }
    };
  }

  if (to.meta.requiresAdmin && !auth.isAdmin.value) {
    return {
      name: "overview"
    };
  }

  if (to.name === "login" && auth.isAuthenticated.value) {
    return {
      name: "overview"
    };
  }

  return true;
});

export default router;
