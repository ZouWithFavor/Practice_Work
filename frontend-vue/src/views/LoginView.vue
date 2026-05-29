<script setup>
import { computed, onMounted, reactive, ref, watch } from "vue";
import { useRoute, useRouter } from "vue-router";

import { useAuthStore } from "../stores/authStore";

const router = useRouter();
const route = useRoute();
const auth = useAuthStore();

const pageError = ref("");
const pageSuccess = ref("");

const loginForm = reactive({
  username: "",
  password: "",
  captcha_code: ""
});

const registerForm = reactive({
  username: "",
  real_name: "",
  password: "",
  confirm_password: "",
  captcha_code: ""
});

const activeTab = computed({
  get() {
    return auth.state.activeTab;
  },
  set(value) {
    auth.setActiveTab(value);
  }
});

const currentScene = computed(() => activeTab.value === "register" ? "REGISTER" : "LOGIN");

const authTitle = computed(() => activeTab.value === "register" ? "创建系统账号" : "欢迎回来");
const authSubtitle = computed(() => (
  activeTab.value === "register"
    ? "第一次使用本系统的用户需进行注册"
    : "登录后继续查看历史检测、结果分析和人工复核进度"
));

function getRedirectTarget() {
  const redirect = String(route.query.redirect || "/");
  return redirect.startsWith("/") ? redirect : "/";
}

function normalizeLoginError(error) {
  const message = String(error?.message || "").toLowerCase();

  if (message.includes("验证码") || message.includes("captcha")) {
    return "验证码错误";
  }

  if (message.includes("不存在") || message.includes("not exist") || message.includes("not found") || message.includes("username")) {
    return "该用户不存在";
  }

  return "密码错误";
}

function normalizeRegisterError(error) {
  const message = String(error?.message || "");
  const normalized = message.toLowerCase();

  if (message.includes("验证码") || normalized.includes("captcha")) {
    return "验证码错误";
  }

  if (message.includes("已存在") || normalized.includes("already exists")) {
    return "该账号已存在，请更换账号或直接登录";
  }

  if (message.includes("两次输入的密码不一致") || normalized.includes("passwords do not match")) {
    return "两次输入的密码不一致";
  }

  return error?.message || "注册失败，请稍后重试";
}

function validateLoginPresence() {
  if (!String(loginForm.username || "").trim()) {
    return "该用户不存在";
  }

  if (!String(loginForm.password || "")) {
    return "密码错误";
  }

  if (!String(loginForm.captcha_code || "").trim()) {
    return "验证码错误";
  }

  return "";
}

function validateUsername(username) {
  const value = String(username || "").trim();
  if (!value) {
    return "请先输入账号";
  }
  if (!/^[A-Za-z0-9_]{4,50}$/.test(value)) {
    return "账号需为 4 到 50 位字母、数字或下划线";
  }
  return "";
}

function validatePassword(password, label = "密码") {
  const value = String(password || "");
  if (!value) {
    return `请先输入${label}`;
  }
  if (value.length < 6 || value.length > 64) {
    return `${label}长度需为 6 到 64 位`;
  }
  return "";
}

function validateCaptcha(code) {
  const value = String(code || "").trim();
  if (!value) {
    return "请先输入验证码";
  }
  if (!/^[A-Za-z0-9]{4,6}$/.test(value)) {
    return "验证码一般为 4 到 6 位字母或数字，请检查后再提交";
  }
  return "";
}

function validateRegisterForm() {
  const realName = String(registerForm.real_name || "").trim();
  return validateUsername(registerForm.username)
    || (realName.length > 100 ? "姓名最多 100 个字符" : "")
    || validatePassword(registerForm.password)
    || validatePassword(registerForm.confirm_password, "确认密码")
    || (registerForm.password !== registerForm.confirm_password ? "两次输入的密码不一致，请重新确认" : "")
    || validateCaptcha(registerForm.captcha_code);
}

async function refreshCaptcha(options = {}) {
  if (options.clearMessage !== false) {
    pageError.value = "";
  }
  await auth.refreshCaptcha(currentScene.value);
}

async function submitLogin() {
  pageError.value = "";
  pageSuccess.value = "";

  const validationError = validateLoginPresence();
  if (validationError) {
    pageError.value = validationError;
    return;
  }

  try {
    await auth.login({
      username: loginForm.username.trim(),
      password: loginForm.password,
      captcha_key: auth.state.captcha.captchaKey,
      captcha_code: loginForm.captcha_code.trim()
    });
    pageSuccess.value = "登录成功，正在进入工作台";
    router.replace(getRedirectTarget());
  } catch (error) {
    pageError.value = normalizeLoginError(error);
    loginForm.captcha_code = "";
    await refreshCaptcha({ clearMessage: false });
  }
}

async function submitRegister() {
  pageError.value = "";
  pageSuccess.value = "";

  const validationError = validateRegisterForm();
  if (validationError) {
    pageError.value = validationError;
    return;
  }

  try {
    await auth.register({
      username: registerForm.username.trim(),
      real_name: registerForm.real_name.trim(),
      password: registerForm.password,
      confirm_password: registerForm.confirm_password,
      captcha_key: auth.state.captcha.captchaKey,
      captcha_code: registerForm.captcha_code.trim()
    });
    pageSuccess.value = "注册成功，已自动登录";
    router.replace(getRedirectTarget());
  } catch (error) {
    pageError.value = normalizeRegisterError(error);
    registerForm.captcha_code = "";
    await refreshCaptcha({ clearMessage: false });
  }
}

watch(currentScene, async () => {
  void refreshCaptcha();
});

onMounted(() => {
  auth.hydrate();
  if (auth.isAuthenticated.value) {
    void router.replace(getRedirectTarget());
    return;
  }

  window.setTimeout(() => {
    void auth.ensureCaptchaForCurrentTab().catch(() => {});
  }, 0);
});
</script>

<template>
  <main class="auth-shell">
    <section class="auth-panel">
      <section class="auth-form-card">
        <div class="auth-card-head">
          <p class="auth-kicker">虚假新闻检测系统</p>
          <h1>{{ authTitle }}</h1>
          <p>{{ authSubtitle }}</p>
        </div>

        <div class="auth-tabs">
          <button
            type="button"
            class="soft-button"
            :class="{ 'is-active': activeTab === 'login' }"
            @click="activeTab = 'login'"
          >
            登录
          </button>
          <button
            type="button"
            class="soft-button"
            :class="{ 'is-active': activeTab === 'register' }"
            @click="activeTab = 'register'"
          >
            注册
          </button>
        </div>

        <form v-if="activeTab === 'login'" class="field-grid auth-form-grid" @submit.prevent="submitLogin">
          <label class="field">
            <span>账号</span>
            <input v-model="loginForm.username" type="text" maxlength="50" autocomplete="username" placeholder="请输入账号" />
          </label>

          <label class="field">
            <span>密码</span>
            <input v-model="loginForm.password" type="password" maxlength="64" autocomplete="current-password" placeholder="请输入密码" />
          </label>

          <div class="field captcha-field">
            <span>验证码</span>
            <div class="captcha-row">
              <input
                v-model="loginForm.captcha_code"
                type="text"
                maxlength="6"
                placeholder="请输入验证码"
                autocomplete="off"
              />
              <img
                v-if="auth.state.captcha.imageDataUrl"
                class="captcha-image"
                :src="auth.state.captcha.imageDataUrl"
                alt="验证码"
              />
              <button type="button" class="soft-button captcha-button" @click="refreshCaptcha">换一张</button>
            </div>
          </div>

          <p v-if="pageError" class="inline-feedback error-text" role="alert">{{ pageError }}</p>
          <p v-if="pageSuccess" class="inline-feedback success-text">{{ pageSuccess }}</p>

          <button class="primary-button auth-submit-button" type="submit" :disabled="auth.state.submitting">
            {{ auth.state.submitting ? "登录中" : "登录" }}
          </button>
        </form>

        <form v-else class="field-grid auth-form-grid" @submit.prevent="submitRegister">
          <label class="field">
            <span>账号</span>
            <input v-model="registerForm.username" type="text" maxlength="50" autocomplete="username" placeholder="设置登录账号" />
          </label>

          <label class="field">
            <span>姓名</span>
            <input v-model="registerForm.real_name" type="text" maxlength="100" autocomplete="name" placeholder="请输入真实姓名" />
          </label>

          <label class="field">
            <span>密码</span>
            <input v-model="registerForm.password" type="password" maxlength="64" autocomplete="new-password" placeholder="设置登录密码" />
          </label>

          <label class="field">
            <span>确认密码</span>
            <input v-model="registerForm.confirm_password" type="password" maxlength="64" autocomplete="new-password" placeholder="再次输入密码" />
          </label>

          <div class="field captcha-field">
            <span>验证码</span>
            <div class="captcha-row">
              <input
                v-model="registerForm.captcha_code"
                type="text"
                maxlength="6"
                placeholder="请输入验证码"
                autocomplete="off"
              />
              <img
                v-if="auth.state.captcha.imageDataUrl"
                class="captcha-image"
                :src="auth.state.captcha.imageDataUrl"
                alt="验证码"
              />
              <button type="button" class="soft-button captcha-button" @click="refreshCaptcha">换一张</button>
            </div>
          </div>

          <p v-if="pageError" class="inline-feedback error-text" role="alert">{{ pageError }}</p>
          <p v-if="pageSuccess" class="inline-feedback success-text">{{ pageSuccess }}</p>

          <button class="primary-button auth-submit-button" type="submit" :disabled="auth.state.submitting">
            {{ auth.state.submitting ? "注册中" : "注册并登录" }}
          </button>
        </form>
      </section>
    </section>
  </main>
</template>
