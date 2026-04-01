(() => {
  const TOKEN_KEY = "veilchat.token";
  const THEME_KEY = "veilchat.theme";
  const FLASH_TOAST_KEY = "veilchat.flash";
  const PENDING_CHAT_KEY = "veilchat.pendingChat";
  const PENDING_NEARBY_USER_KEY = "veilchat.pendingNearbyUser";
  const PENDING_REQUEST_KEY = "veilchat.pendingRequest";
  const AUTH_PAGE = "/index.html";
  const HOME_PAGE = "/home.html";
  const DASHBOARD_PAGE = "/dashboard.html";
  const NEARBY_PAGE = "/nearby.html";
  const REQUESTS_PAGE = "/requests.html";
  const PROFILE_PAGE = "/profile.html";
  const SECURITY_PAGE = "/security.html";
  const APP_CACHE_BUSTER = "20260329-1";
  const WS_PATH = "/ws";
  const QUICK_EMOJIS = ["👍", "❤️", "😂", "😮", "😢"];
  const MESSAGE_PAGE_SIZE = 40;
  const CALL_ICE_SERVERS = [
    { urls: "stun:stun.l.google.com:19302" },
    { urls: "stun:global.stun.twilio.com:3478" }
  ];

  const state = {
    token: localStorage.getItem(TOKEN_KEY) || "",
    theme: localStorage.getItem(THEME_KEY) || "dark",
    authed: false,
    authTab: "login",
    user: null,
    profileDraft: null,
    view: "chats",
    chats: [],
    chatDetails: {},
    activeChatId: "",
    chatSearch: "",
    messagesByChat: {},
    pagerByChat: {},
    messageDrafts: {},
    replyDrafts: {},
    reactionDrafts: {},
    nearbyUsers: [],
    nearbyFilter: "",
    nearbyRadius: 25,
    nearbyError: "",
    nearbyTimer: null,
    requests: { incoming: [], outgoing: [] },
    requestTab: "incoming",
    selectedNearbyUserId: "",
    selectedRequestId: "",
    appStats: {
      unreadMessageCount: 0,
      pendingRequestCount: 0,
      serverTime: ""
    },
    groupSelection: new Set(),
    groupTitle: "",
    requestIntro: "Hi, I would like to connect.",
    pendingFile: null,
    typingByChat: {},
    onlineUsers: {},
    typingTimer: null,
    socket: null,
    socketReady: false,
    socketAuthed: false,
    reconnectTimer: null,
    pingTimer: null,
    disconnectRequested: false,
    pendingRequests: 0,
    page: "auth",
    notificationsEnabled: typeof Notification !== "undefined" && Notification.permission === "granted",
    call: {
      active: false,
      incoming: false,
      mode: "video",
      status: "idle",
      title: "No active call",
      message: "Waiting for a call",
      chatId: "",
      remoteUserId: "",
      incomingOffer: null,
      peerConnection: null,
      localStream: null,
      remoteStream: null,
      muted: false,
      cameraOff: false
    }
  };

  const VIEW_PAGE_BY_VIEW = {
    home: HOME_PAGE,
    chats: DASHBOARD_PAGE,
    nearby: NEARBY_PAGE,
    requests: REQUESTS_PAGE,
    profile: PROFILE_PAGE,
    security: SECURITY_PAGE
  };

  const VIEW_BY_PAGE = {
    home: "home",
    dashboard: "chats",
    nearby: "nearby",
    requests: "requests",
    profile: "profile",
    security: "security"
  };

  const dom = {};

  document.addEventListener("DOMContentLoaded", init);

  function init() {
    cacheDom();
    state.page = document.body?.dataset?.page || (dom.authScreen ? "auth" : "home");
    state.view = viewForPage(state.page) || state.view;
    const currentPage = state.page === "auth"
      ? AUTH_PAGE
      : pageForView(viewForPage(state.page) || state.view);
    if (state.page === "auth" && !dom.authScreen) {
      window.location.replace(freshUrl(currentPage));
      return;
    }
    if (state.page !== "auth" && !dom.appScreen) {
      window.location.replace(freshUrl(currentPage));
      return;
    }
    applyTheme(state.theme);
    bindEvents();
    bindCallEvents();
    bindModalEvents();
    updateLoadingState();
    boot().catch(reportError);
  }

  function cacheDom() {
    dom.authScreen = document.getElementById("auth-screen");
    dom.appScreen = document.getElementById("app-screen");
    dom.loginForm = document.getElementById("login-form");
    dom.registerForm = document.getElementById("register-form");
    dom.loginAuthError = document.querySelector("[data-auth-error='login']");
    dom.registerAuthError = document.querySelector("[data-auth-error='register']");
    dom.sidebarControls = document.getElementById("sidebar-controls");
    dom.sidebarList = document.getElementById("sidebar-list");
    dom.contentHeader = document.getElementById("content-header");
    dom.contentBody = document.getElementById("content-body");
    dom.toastStack = document.getElementById("toast-stack");
    dom.connectionPill = document.getElementById("connection-pill");
    dom.userPill = document.getElementById("user-pill");
    dom.modalLayer = document.getElementById("modal-layer");
    dom.callOverlay = document.getElementById("call-overlay");
    dom.remoteVideo = document.getElementById("remote-video");
    dom.localVideo = document.getElementById("local-video");
    dom.callTitle = document.getElementById("call-title");
    dom.callStatus = document.getElementById("call-status");
    dom.fileInput = document.getElementById("file-input");
    dom.loadingIndicator = document.getElementById("loading-indicator");
    dom.loadingLabel = document.getElementById("loading-label");
  }

  function bindEvents() {
    document.addEventListener("click", onClick);
    document.addEventListener("input", onInput);
    document.addEventListener("change", onChange);
    document.addEventListener("submit", onSubmit);
    document.addEventListener("keydown", onKeydown);
    document.addEventListener("visibilitychange", () => {
      if (!document.hidden) {
        maybeMarkRead(state.activeChatId);
      }
    });
    window.addEventListener("beforeunload", () => {
      state.disconnectRequested = true;
      stopSocketTimers();
      closeSocket();
    });
  }

  function bindModalEvents() {
    if (!dom.modalLayer) {
      return;
    }
    dom.modalLayer.addEventListener("click", (event) => {
      if (event.target === dom.modalLayer || event.target.closest("[data-action='close-modal']")) {
        closeModal();
      }
    });
  }

  function bindCallEvents() {
    if (!dom.callOverlay) {
      return;
    }
    dom.callOverlay.addEventListener("click", (event) => {
      const button = event.target.closest("[data-action]");
      if (!button) {
        return;
      }
      const action = button.dataset.action;
      if (action === "accept-call") {
        acceptIncomingCall().catch(reportError);
      } else if (action === "decline-call") {
        declineIncomingCall().catch(reportError);
      } else if (action === "mute-call") {
        toggleMute();
      } else if (action === "camera-call") {
        toggleCamera();
      } else if (action === "end-call") {
        endCall("Call ended").catch(reportError);
      }
    });
  }

  async function boot() {
    renderThemeToggle();
    if (state.page === "auth") {
      if (!state.token) {
        renderAuth();
        showQueuedFlashToast();
        return;
      }

      try {
        state.user = await apiRequest("/api/auth/me");
        state.authed = true;
        state.profileDraft = profileDraftFromUser(state.user);
        state.onlineUsers[state.user.id] = true;
        navigateToHomePage();
      } catch (error) {
        clearSession();
        renderAuth();
      }
      showQueuedFlashToast();
      return;
    }

    if (!state.token) {
      navigateToAuthPage();
      return;
    }

    try {
      hydrateQueuedRequestSelection();
      state.view = viewForPage(state.page) || state.view;
      await loadBootstrap();
      connectSocket();
      await loadVisiblePageData({ bootstrapLoaded: true });
      showQueuedFlashToast();
    } catch (error) {
      clearSession();
      navigateToAuthPage();
    }
  }

  function applyTheme(theme) {
    document.documentElement.setAttribute("data-theme", theme);
  }

  function renderThemeToggle() {
    const icon = state.theme === "dark" ? "🌙" : "☀️";
    document.querySelectorAll("[data-action='toggle-theme']").forEach((button) => {
      button.textContent = icon;
    });
  }

  function freshUrl(path) {
    const url = new URL(path, window.location.origin);
    url.searchParams.set("v", APP_CACHE_BUSTER);
    return `${url.pathname}${url.search}`;
  }

  function renderConnectionStatus(kind, label) {
    if (!dom.connectionPill) {
      return;
    }
    if (!kind) {
      if (!state.socketReady) {
        kind = "warn";
        label = state.socketAuthed ? "Syncing" : "Connecting";
      } else {
        kind = "ok";
        label = "Live";
      }
    }
    dom.connectionPill.className = `status-pill is-${kind}`;
    dom.connectionPill.textContent = label;
  }

  function renderAuth() {
    state.view = "chats";
    if (!dom.authScreen) {
      if (state.page !== "auth") {
        navigateToAuthPage();
      }
      return;
    }
    dom.authScreen.classList.remove("hidden");
    if (dom.appScreen) {
      dom.appScreen.classList.add("hidden");
    }
    renderConnectionStatus("off", "Offline");
    clearAuthFormErrors(dom.loginForm);
    clearAuthFormErrors(dom.registerForm);
    switchAuthTab(state.authTab);
  }

  function renderApp() {
    if (!dom.appScreen) {
      if (state.page !== "auth") {
        navigateToViewPage(state.view || "home");
      }
      return;
    }
    if (dom.authScreen) {
      dom.authScreen.classList.add("hidden");
    }
    dom.appScreen.classList.remove("hidden");
    renderTopBar();
    syncTopBarButtons();
    renderSidebarControls();
    renderSidebarList();
    renderContentHeader();
    renderContentBody();
    renderConnectionStatus();
    renderThemeToggle();
  }

  function renderTopBar() {
    if (!state.user) {
      return;
    }
    dom.userPill.textContent = `@${state.user.username} · ${state.user.online ? "Online" : "Away"}`;
  }

  function syncTopBarButtons() {
    [
      { view: "home", title: "Home" },
      { view: "security", title: "Trust center" }
    ].forEach(({ view, title }) => {
      document.querySelectorAll(`[data-view='${view}']`).forEach((button) => {
        const active = state.view === view;
        button.classList.toggle("is-active", active);
        button.setAttribute("aria-current", active ? "page" : "false");
        button.setAttribute("title", active ? title : `Open ${title.toLowerCase()}`);
      });
    });
    document.querySelectorAll("[data-action='enable-notifications']").forEach((button) => {
      button.classList.toggle("is-active", state.notificationsEnabled);
      button.setAttribute("aria-pressed", state.notificationsEnabled ? "true" : "false");
      button.setAttribute("title", state.notificationsEnabled ? "Notifications enabled" : "Enable notifications");
    });
  }

  function switchAuthTab(tab) {
    state.authTab = tab;
    document.querySelectorAll(".auth-tab").forEach((button) => {
      button.classList.toggle("active", button.dataset.authTab === tab);
    });
    if (dom.loginForm) {
      dom.loginForm.classList.toggle("hidden", tab !== "login");
    }
    if (dom.registerForm) {
      dom.registerForm.classList.toggle("hidden", tab !== "register");
    }
    clearAuthFormErrors(dom.loginForm);
    clearAuthFormErrors(dom.registerForm);
  }

  function authErrorElement(form) {
    if (!form) return null;
    return form.id === "register-form" ? dom.registerAuthError : dom.loginAuthError;
  }

  function clearAuthFormErrors(form) {
    if (!form) return;
    form.querySelectorAll("[data-field-error]").forEach((node) => {
      node.textContent = "";
    });
    form.querySelectorAll("label.has-error").forEach((label) => {
      label.classList.remove("has-error");
    });
    form.querySelectorAll("[aria-invalid='true']").forEach((field) => {
      field.removeAttribute("aria-invalid");
    });
    const errorEl = authErrorElement(form);
    if (errorEl) {
      errorEl.textContent = "";
      errorEl.classList.add("hidden");
    }
  }

  function setAuthFormError(form, message) {
    const errorEl = authErrorElement(form);
    if (!errorEl) return;
    errorEl.textContent = message || "";
    errorEl.classList.toggle("hidden", !message);
  }

  function setFieldError(form, fieldName, message) {
    if (!form) return;
    const field = form.querySelector(`[name="${fieldName}"]`);
    const errorEl = form.querySelector(`[data-field-error="${fieldName}"]`);
    if (field) {
      if (message) {
        field.setAttribute("aria-invalid", "true");
        field.closest("label")?.classList.add("has-error");
      } else {
        field.removeAttribute("aria-invalid");
        field.closest("label")?.classList.remove("has-error");
      }
    }
    if (errorEl) {
      errorEl.textContent = message || "";
    }
  }

  function validateAuthForm(form) {
    if (!(form instanceof HTMLFormElement)) {
      return false;
    }

    clearAuthFormErrors(form);
    const data = readFormData(form);
    const issues = [];

    if (form.id === "login-form") {
      const identifier = String(data.identifier || "").trim();
      const password = String(data.password || "");
      if (!identifier) {
        issues.push({ field: "identifier", message: "Enter your email or username." });
      }
      if (!password) {
        issues.push({ field: "password", message: "Enter your password." });
      }
    } else if (form.id === "register-form") {
      const username = String(data.username || "").trim();
      const email = String(data.email || "").trim();
      const password = String(data.password || "");
      const latitude = String(data.latitude ?? "").trim();
      const longitude = String(data.longitude ?? "").trim();

      if (username.length < 3) {
        issues.push({ field: "username", message: "Use at least 3 characters for your username." });
      }
      if (!email) {
        issues.push({ field: "email", message: "Enter your email address." });
      } else {
        const emailField = form.querySelector('[name="email"]');
        if (emailField && !emailField.checkValidity()) {
          issues.push({ field: "email", message: "Enter a valid email address." });
        }
      }
      if (password.length < 8) {
        issues.push({ field: "password", message: "Use at least 8 characters for your password." });
      }
      if ((latitude && !longitude) || (!latitude && longitude)) {
        issues.push({ field: "latitude", message: "Enter both latitude and longitude, or leave both blank." });
        issues.push({ field: "longitude", message: "Enter both latitude and longitude, or leave both blank." });
      }
    }

    if (issues.length) {
      issues.forEach((issue) => setFieldError(form, issue.field, issue.message));
      setAuthFormError(form, issues.length === 1 ? issues[0].message : "Please fix the highlighted fields.");
      return false;
    }

    setAuthFormError(form, "");
    return true;
  }

  function handleAuthError(form, error) {
    const message = error?.message || "Unable to complete that action.";
    setAuthFormError(form, message);
    showToast(form.id === "login-form" ? "Sign in failed" : "Registration failed", message, "error");
  }

  function navigateToAuthPage() {
    window.location.replace(freshUrl(AUTH_PAGE));
  }

  function navigateToHomePage() {
    window.location.replace(freshUrl(HOME_PAGE));
  }

  function navigateToDashboardPage() {
    window.location.replace(freshUrl(DASHBOARD_PAGE));
  }

  function viewForPage(page) {
    return VIEW_BY_PAGE[page] || "";
  }

  function pageForView(view) {
    return VIEW_PAGE_BY_VIEW[view] || DASHBOARD_PAGE;
  }

  function queuePendingChat(chatId) {
    if (!chatId) {
      return;
    }
    sessionStorage.setItem(PENDING_CHAT_KEY, String(chatId));
  }

  function consumePendingChat() {
    const chatId = sessionStorage.getItem(PENDING_CHAT_KEY) || "";
    if (chatId) {
      sessionStorage.removeItem(PENDING_CHAT_KEY);
    }
    return chatId;
  }

  function queuePendingNearbyUser(userId) {
    if (!userId) {
      return;
    }
    sessionStorage.setItem(PENDING_NEARBY_USER_KEY, String(userId));
  }

  function consumePendingNearbyUser() {
    const userId = sessionStorage.getItem(PENDING_NEARBY_USER_KEY) || "";
    if (userId) {
      sessionStorage.removeItem(PENDING_NEARBY_USER_KEY);
    }
    return userId;
  }

  function queuePendingRequest(requestId, requestTab = "incoming") {
    if (!requestId) {
      return;
    }
    sessionStorage.setItem(PENDING_REQUEST_KEY, JSON.stringify({
      requestId: String(requestId),
      requestTab: requestTab === "outgoing" ? "outgoing" : "incoming"
    }));
  }

  function consumePendingRequest() {
    const raw = sessionStorage.getItem(PENDING_REQUEST_KEY) || "";
    if (raw) {
      sessionStorage.removeItem(PENDING_REQUEST_KEY);
    }
    if (!raw) {
      return null;
    }
    try {
      const parsed = JSON.parse(raw);
      const requestId = String(parsed?.requestId || "");
      if (!requestId) {
        return null;
      }
      return {
        requestId,
        requestTab: parsed?.requestTab === "outgoing" ? "outgoing" : "incoming"
      };
    } catch {
      return { requestId: raw, requestTab: "incoming" };
    }
  }

  function navigateToViewPage(view) {
    const targetPage = pageForView(view);
    if (new URL(targetPage, window.location.origin).pathname === window.location.pathname) {
      return false;
    }
    window.location.replace(freshUrl(targetPage));
    return true;
  }

  function switchView(view) {
    const nextView = VIEW_PAGE_BY_VIEW[view] ? view : "chats";
    const targetPage = pageForView(nextView);
    const currentPath = window.location.pathname;
    const targetPath = new URL(targetPage, window.location.origin).pathname;
    if (state.view === "chats" && state.activeChatId && nextView !== "chats") {
      queuePendingChat(state.activeChatId);
    }
    if (state.view === "nearby" && state.selectedNearbyUserId && nextView !== "nearby") {
      queuePendingNearbyUser(state.selectedNearbyUserId);
    }
    if (state.view === "requests" && state.selectedRequestId && nextView !== "requests") {
      queuePendingRequest(state.selectedRequestId, state.requestTab);
    }
    if (targetPath !== currentPath) {
      navigateToViewPage(nextView);
      return;
    }
    state.view = nextView;
    state.selectedRequestId = "";
    renderApp();
    if (nextView === "nearby") {
      loadNearby().catch(reportError);
    } else if (nextView === "requests") {
      loadRequests().catch(reportError);
    } else if (nextView === "chats") {
      loadChats()
        .then(() => {
          if (!state.activeChatId && state.chats.length) {
            return openChat(state.chats[0].id);
          }
          return null;
        })
        .catch(reportError);
    }
  }

  function toggleTheme() {
    state.theme = state.theme === "dark" ? "light" : "dark";
    localStorage.setItem(THEME_KEY, state.theme);
    applyTheme(state.theme);
    renderThemeToggle();
  }

  function clearSession() {
    state.token = "";
    state.user = null;
    state.profileDraft = null;
    state.authed = false;
    state.socketAuthed = false;
    state.socketReady = false;
    state.view = "chats";
    state.activeChatId = "";
    state.chatSearch = "";
    state.messagesByChat = {};
    state.pagerByChat = {};
    state.messageDrafts = {};
    state.replyDrafts = {};
    state.reactionDrafts = {};
    state.nearbyUsers = [];
    state.nearbyFilter = "";
    state.nearbyError = "";
    state.requests = { incoming: [], outgoing: [] };
    state.requestTab = "incoming";
    state.selectedNearbyUserId = "";
    state.selectedRequestId = "";
    state.appStats = {
      unreadMessageCount: 0,
      pendingRequestCount: 0,
      serverTime: ""
    };
    state.groupSelection = new Set();
    state.groupTitle = "";
    state.requestIntro = "Hi, I would like to connect.";
    state.pendingFile = null;
    state.typingByChat = {};
    state.onlineUsers = {};
    sessionStorage.removeItem(PENDING_REQUEST_KEY);
    state.call = {
      active: false,
      incoming: false,
      mode: "video",
      status: "idle",
      title: "No active call",
      message: "Waiting for a call",
      chatId: "",
      remoteUserId: "",
      incomingOffer: null,
      peerConnection: null,
      localStream: null,
      remoteStream: null,
      muted: false,
      cameraOff: false
    };
    localStorage.removeItem(TOKEN_KEY);
    sessionStorage.removeItem(PENDING_CHAT_KEY);
    sessionStorage.removeItem(PENDING_NEARBY_USER_KEY);
    closeSocket();
  }

  function profileDraftFromUser(user) {
    return {
      username: user.username || "",
      email: user.email || "",
      bio: user.bio || "",
      avatarUrl: user.avatarUrl || "",
      discoverable: Boolean(user.discoverable),
      latitude: user.latitude,
      longitude: user.longitude,
      role: user.role || "user"
    };
  }

  function escapeHtml(value) {
    return String(value ?? "")
      .replaceAll("&", "&amp;")
      .replaceAll("<", "&lt;")
      .replaceAll(">", "&gt;")
      .replaceAll('"', "&quot;")
      .replaceAll("'", "&#39;");
  }

  function fmtTime(value) {
    if (!value) {
      return "";
    }
    return new Date(value).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
  }

  function fmtDateTime(value) {
    if (!value) {
      return "Unknown";
    }
    return new Date(value).toLocaleString([], {
      year: "numeric",
      month: "short",
      day: "numeric",
      hour: "numeric",
      minute: "2-digit"
    });
  }

  function fmtAgo(value) {
    if (!value) {
      return "just now";
    }
    const diff = Date.now() - new Date(value).getTime();
    const minutes = Math.max(1, Math.round(diff / 60000));
    if (minutes < 60) return `${minutes}m ago`;
    const hours = Math.round(minutes / 60);
    if (hours < 24) return `${hours}h ago`;
    return `${Math.round(hours / 24)}d ago`;
  }

  function truncate(value, max) {
    const text = String(value || "");
    return text.length > max ? `${text.slice(0, max - 1)}…` : text;
  }

  function parseMaybeNumber(value) {
    if (value === "" || value === null || value === undefined) {
      return null;
    }
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : null;
  }

  function readFormData(form) {
    const fd = new FormData(form);
    const data = {};
    for (const [key, value] of fd.entries()) {
      const element = form.elements[key];
      if (element && element.type === "checkbox") {
        data[key] = element.checked;
      } else {
        data[key] = value;
      }
    }
    return data;
  }

  function showToast(title, message, tone = "info") {
    const toast = document.createElement("article");
    toast.className = "toast";
    toast.dataset.tone = tone;
    toast.innerHTML = `<strong>${escapeHtml(title)}</strong><p>${escapeHtml(message)}</p>`;
    dom.toastStack.appendChild(toast);
    setTimeout(() => toast.remove(), 3500);
  }

  function queueFlashToast(title, message, tone = "info") {
    sessionStorage.setItem(FLASH_TOAST_KEY, JSON.stringify({ title, message, tone }));
  }

  function showQueuedFlashToast() {
    const raw = sessionStorage.getItem(FLASH_TOAST_KEY);
    if (!raw) {
      return;
    }
    sessionStorage.removeItem(FLASH_TOAST_KEY);
    try {
      const payload = JSON.parse(raw);
      showToast(payload.title || "Notice", payload.message || "", payload.tone || "info");
    } catch {
      showToast("Notice", String(raw), "info");
    }
  }

  async function copyText(text) {
    const value = String(text || "");
    if (!value) {
      throw new Error("Nothing to copy.");
    }
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(value);
      return;
    }
    const textarea = document.createElement("textarea");
    textarea.value = value;
    textarea.setAttribute("readonly", "true");
    textarea.style.position = "fixed";
    textarea.style.opacity = "0";
    textarea.style.pointerEvents = "none";
    document.body.appendChild(textarea);
    textarea.select();
    const ok = document.execCommand("copy");
    textarea.remove();
    if (!ok) {
      throw new Error("Clipboard access is unavailable.");
    }
  }

  function updateLoadingState() {
    const busy = state.pendingRequests > 0;
    document.body.classList.toggle("is-loading", busy);
    if (dom.loadingIndicator) {
      dom.loadingIndicator.classList.toggle("hidden", !busy);
      dom.loadingIndicator.setAttribute("aria-hidden", String(!busy));
    }
    if (dom.loadingLabel) {
      dom.loadingLabel.textContent = busy
        ? (state.pendingRequests > 1 ? `Working on ${state.pendingRequests} requests...` : "Loading...")
        : "";
    }
  }

  function setLoadingState(delta) {
    state.pendingRequests = Math.max(0, state.pendingRequests + delta);
    updateLoadingState();
  }

  function reportError(error) {
    if (!error) return;
    console.error(error);
    showToast("Error", error.message || "Something went wrong", "error");
  }

  async function apiRequest(path, options = {}) {
    const headers = new Headers(options.headers || {});
    const method = (options.method || "GET").toUpperCase();
    const timeoutMs = Number.isFinite(options.timeoutMs) ? options.timeoutMs : 15000;
    const retries = Number.isFinite(options.retries)
      ? Math.max(0, options.retries)
      : (method === "GET" || method === "HEAD" ? 2 : 0);
    const retryDelayMs = Number.isFinite(options.retryDelayMs) ? options.retryDelayMs : 300;
    if (state.token && !headers.has("Authorization") && !options.skipAuth) {
      headers.set("Authorization", `Bearer ${state.token}`);
    }
    if (options.body && !(options.body instanceof FormData) && !headers.has("Content-Type")) {
      headers.set("Content-Type", "application/json");
    }
    setLoadingState(1);
    try {
      let lastError = null;
      for (let attempt = 0; attempt <= retries; attempt += 1) {
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), timeoutMs);
        try {
          const response = await fetch(path, {
            method,
            headers,
            body: options.body instanceof FormData ? options.body : options.body,
            credentials: "same-origin",
            cache: "no-store",
            signal: controller.signal
          });
          const payload = await readResponsePayload(response);
          if (!response.ok) {
            if (response.status === 401 && !options.skipUnauthorized) {
              clearSession();
              if (state.page === "auth") {
                renderAuth();
              } else {
                navigateToAuthPage();
              }
            }
            const error = buildApiError(response, payload);
            if (shouldRetryResponse(response.status, method) && attempt < retries) {
              lastError = error;
              await wait(retryDelayMs * (attempt + 1));
              continue;
            }
            throw error;
          }
          return unwrapApiData(payload);
        } catch (error) {
          const normalized = normalizeApiError(error);
          if (normalized.statusCode === 401 && !options.skipUnauthorized) {
            clearSession();
            if (state.page === "auth") {
              renderAuth();
            } else {
              navigateToAuthPage();
            }
          }
          if (shouldRetryError(normalized, method) && attempt < retries) {
            lastError = normalized;
            await wait(retryDelayMs * (attempt + 1));
            continue;
          }
          throw normalized;
        } finally {
          clearTimeout(timer);
        }
      }
      throw lastError || new Error("Request failed");
    } finally {
      setLoadingState(-1);
    }
  }

  async function readResponsePayload(response) {
    if (response.status === 204) {
      return null;
    }
    const text = await response.text();
    if (!text) {
      return null;
    }
    const contentType = response.headers.get("content-type") || "";
    if (contentType.includes("application/json")) {
      try {
        return JSON.parse(text);
      } catch {
        return text;
      }
    }
    return text;
  }

  function unwrapApiData(payload) {
    if (payload && typeof payload === "object" && "data" in payload && ("status" in payload || "message" in payload)) {
      return payload.data;
    }
    return payload;
  }

  function buildApiError(response, payload) {
    const message = extractMessage(payload) || response.statusText || "Request failed";
    const error = new Error(message);
    error.statusCode = response.status;
    error.details = payload;
    return error;
  }

  function normalizeApiError(error) {
    if (error instanceof Error) {
      if (error.name === "AbortError") {
        const timeoutError = new Error("Request timed out");
        timeoutError.statusCode = 0;
        return timeoutError;
      }
      if (typeof error.statusCode !== "number") {
        error.statusCode = 0;
      }
      return error;
    }
    const fallback = new Error(String(error || "Request failed"));
    fallback.statusCode = 0;
    return fallback;
  }

  function shouldRetryResponse(status, method) {
    if (!["GET", "HEAD"].includes(method)) {
      return false;
    }
    return status === 408 || status === 425 || status === 429 || (status >= 500 && status <= 599);
  }

  function shouldRetryError(error, method) {
    if (!["GET", "HEAD"].includes(method)) {
      return false;
    }
    return error.statusCode === 0 || error.statusCode >= 500;
  }

  function wait(ms) {
    return new Promise((resolve) => setTimeout(resolve, ms));
  }

  function extractMessage(payload) {
    if (!payload) return "";
    if (typeof payload === "string") return payload;
    return payload.message || payload.error || payload.detail || payload.details || "";
  }

  async function loadBootstrap({ radiusKm = state.nearbyRadius } = {}) {
    const params = new URLSearchParams();
    const radius = Number(radiusKm);
    if (Number.isFinite(radius) && radius > 0) {
      params.set("radiusKm", String(radius));
    }
    const path = params.toString() ? `/api/app/bootstrap?${params.toString()}` : "/api/app/bootstrap";
    const data = await apiRequest(path);
    applyBootstrap(data);
    return data;
  }

  function applyBootstrap(data) {
    if (!data || typeof data !== "object") {
      return;
    }
    if (data.user) {
      state.user = data.user;
      state.authed = true;
      state.profileDraft = profileDraftFromUser(data.user);
      if (data.user.id) {
        state.onlineUsers[data.user.id] = true;
      }
    }
    state.chats = Array.isArray(data.chats) ? data.chats : [];
    state.nearbyUsers = Array.isArray(data.nearbyUsers) ? data.nearbyUsers : [];
    state.nearbyError = String(data.nearbyError || "");
    state.requests = {
      incoming: Array.isArray(data.incomingRequests) ? data.incomingRequests.filter((request) => request?.status === "pending") : [],
      outgoing: Array.isArray(data.outgoingRequests) ? data.outgoingRequests : []
    };
    state.appStats = {
      unreadMessageCount: Number.isFinite(Number(data.unreadMessageCount)) ? Number(data.unreadMessageCount) : 0,
      pendingRequestCount: Number.isFinite(Number(data.pendingRequestCount)) ? Number(data.pendingRequestCount) : state.requests.incoming.length,
      serverTime: typeof data.serverTime === "string" ? data.serverTime : ""
    };
    syncBootstrapSelections();
  }

  function syncBootstrapSelections() {
    const chatIds = new Set(state.chats.map((chat) => chat.id));
    if (state.activeChatId && !chatIds.has(state.activeChatId)) {
      state.activeChatId = "";
    }
    const nearbyIds = new Set(state.nearbyUsers.map((user) => user.id));
    if (state.selectedNearbyUserId && !nearbyIds.has(state.selectedNearbyUserId)) {
      state.selectedNearbyUserId = "";
    }
    const incomingIds = new Set(state.requests.incoming.map((request) => request.id));
    const outgoingIds = new Set(state.requests.outgoing.map((request) => request.id));
    if (state.selectedRequestId) {
      if (incomingIds.has(state.selectedRequestId)) {
        state.requestTab = "incoming";
      } else if (outgoingIds.has(state.selectedRequestId)) {
        state.requestTab = "outgoing";
      } else {
        state.selectedRequestId = "";
      }
    }
    syncAppStatsFromState();
  }

  function syncAppStatsFromState() {
    state.appStats.unreadMessageCount = state.chats.reduce((sum, chat) => sum + Number(chat?.unreadCount || 0), 0);
    state.appStats.pendingRequestCount = state.requests.incoming.filter((request) => request?.status === "pending").length;
    if (dom.appScreen) {
      if (state.view === "home" || state.view === "security") {
        renderSidebarList();
        renderContentHeader();
        renderContentBody();
      } else {
        renderSidebarList();
        renderContentHeader();
      }
    }
  }

  async function loadAll() {
    try {
      await loadBootstrap();
    } catch (error) {
      reportError(error);
      await Promise.allSettled([loadChats(), loadNearby(), loadRequests()]);
    }
    if (state.view === "chats" && !state.activeChatId && state.chats.length) {
      await openChat(state.chats[0].id);
    }
    renderApp();
  }

  async function loadVisiblePageData({ bootstrapLoaded = false } = {}) {
    if (state.view === "home") {
      try {
        if (!bootstrapLoaded) {
          await loadBootstrap();
        }
      } catch (error) {
        reportError(error);
      }
      renderApp();
      return;
    }
    if (state.view === "security") {
      try {
        if (!bootstrapLoaded) {
          await loadBootstrap();
        }
      } catch (error) {
        reportError(error);
      }
      renderApp();
      return;
    }
    if (state.view === "chats") {
      const pendingChatId = sessionStorage.getItem(PENDING_CHAT_KEY) || "";
      try {
        if (!bootstrapLoaded) {
          await loadBootstrap();
        }
        if (pendingChatId) {
          sessionStorage.removeItem(PENDING_CHAT_KEY);
          await openChat(pendingChatId);
          return;
        }
        if (!state.activeChatId && state.chats.length) {
          await openChat(state.chats[0].id);
          return;
        }
        renderApp();
      } catch (error) {
        reportError(error);
        renderApp();
      }
      return;
    }
    if (state.view === "nearby") {
      try {
        if (!bootstrapLoaded) {
          await loadBootstrap();
        }
        const pendingNearbyUserId = consumePendingNearbyUser();
        if (pendingNearbyUserId) {
          state.selectedNearbyUserId = pendingNearbyUserId;
        }
        syncBootstrapSelections();
        renderApp();
      } catch (error) {
        reportError(error);
        renderApp();
      }
      return;
    }
    if (state.view === "requests") {
      try {
        if (!bootstrapLoaded) {
          await loadBootstrap();
        }
      } catch (error) {
        reportError(error);
      }
      renderApp();
      return;
    }
    renderApp();
  }

  async function loadChats() {
    const data = await apiRequest("/api/chats");
    state.chats = Array.isArray(data) ? data : [];
    syncBootstrapSelections();
    renderSidebarList();
    renderContentHeader();
    if (state.view === "chats") {
      renderContentBody();
    }
  }

  async function loadNearby() {
    if (!state.user || state.user.latitude == null || state.user.longitude == null) {
      state.nearbyUsers = [];
      state.nearbyError = "Set your location before discovering nearby users.";
      syncBootstrapSelections();
      renderSidebarList();
      renderContentHeader();
      if (state.view === "nearby") {
        renderContentBody();
      }
      return;
    }

    try {
      const data = await apiRequest(`/api/nearby?radiusKm=${encodeURIComponent(state.nearbyRadius)}`);
      state.nearbyUsers = Array.isArray(data) ? data : [];
      state.nearbyError = "";
      const pendingNearbyUserId = consumePendingNearbyUser();
      if (pendingNearbyUserId) {
        state.selectedNearbyUserId = pendingNearbyUserId;
      }
    } catch (error) {
      state.nearbyUsers = [];
      state.nearbyError = error.message || "Set your location before discovering nearby users.";
    }
    syncBootstrapSelections();
    renderSidebarList();
    renderContentHeader();
    if (state.view === "nearby") {
      renderContentBody();
    }
  }

  async function loadRequests() {
    const [incoming, outgoing] = await Promise.all([
      apiRequest("/api/chat-requests/incoming"),
      apiRequest("/api/chat-requests/outgoing")
    ]);
    const pendingIncoming = Array.isArray(incoming) ? incoming.filter((item) => item?.status === "pending") : [];
    state.requests = {
      incoming: pendingIncoming,
      outgoing: Array.isArray(outgoing) ? outgoing : []
    };
    syncBootstrapSelections();
    renderSidebarList();
    renderContentHeader();
    if (state.view === "requests") {
      renderContentBody();
    }
  }

  async function loadChatDetail(chatId) {
    if (!chatId) {
      return null;
    }
    if (state.chatDetails[chatId]) {
      return state.chatDetails[chatId];
    }
    const detail = await apiRequest(`/api/chats/${encodeURIComponent(chatId)}`);
    state.chatDetails[chatId] = {
      ...detail,
      participantMap: Object.fromEntries((detail.participantIds || []).map((id, index) => [id, detail.participantUsernames?.[index] || ""]))
    };
    return state.chatDetails[chatId];
  }

  async function loadMessages(chatId, { before = "", appendOlder = false, silent = false } = {}) {
    if (!chatId) {
      return [];
    }
    const params = new URLSearchParams();
    params.set("limit", String(MESSAGE_PAGE_SIZE));
    if (before) {
      params.set("before", before);
    }
    const items = await apiRequest(`/api/chats/${encodeURIComponent(chatId)}/messages?${params.toString()}`);
    const current = state.messagesByChat[chatId] || [];
    const merged = mergeMessages(appendOlder ? items : current, appendOlder ? current : items);
    state.messagesByChat[chatId] = merged.sort((a, b) => timeValue(a.sentAt) - timeValue(b.sentAt));
    state.pagerByChat[chatId] = {
      hasMore: Array.isArray(items) && items.length === MESSAGE_PAGE_SIZE,
      before: state.messagesByChat[chatId][0]?.sentAt || ""
    };
    if (!silent && state.view === "chats" && state.activeChatId === chatId) {
      renderContentBody();
      maybeMarkRead(chatId);
    }
    return state.messagesByChat[chatId];
  }

  async function openChat(chatId) {
    if (!chatId) {
      return;
    }
    queuePendingChat(chatId);
    if (state.page !== "dashboard") {
      navigateToDashboardPage();
      return;
    }
    state.view = "chats";
    state.activeChatId = chatId;
    state.pendingFile = null;
    if (dom.fileInput) {
      dom.fileInput.value = "";
    }
    await loadChatDetail(chatId);
    await loadMessages(chatId);
    const currentChat = state.chats.find((item) => item.id === chatId);
    if (currentChat) {
      currentChat.unreadCount = 0;
      syncAppStatsFromState();
    }
    renderApp();
    focusComposerInput(chatId);
  }

  function hydrateQueuedRequestSelection() {
    const pendingRequest = consumePendingRequest();
    if (!pendingRequest?.requestId) {
      return;
    }
    state.requestTab = pendingRequest.requestTab;
    state.selectedRequestId = pendingRequest.requestId;
  }

  function filteredChats() {
    const query = state.chatSearch?.trim().toLowerCase() || "";
    if (!query) {
      return state.chats;
    }
    return state.chats.filter((chat) => {
      const haystack = [chat.title, chat.lastMessagePreview, chat.type, ...(chat.participantUsernames || [])]
        .filter(Boolean)
        .join(" ")
        .toLowerCase();
      return haystack.includes(query);
    });
  }

  function filteredNearby() {
    const query = state.nearbyFilter?.trim().toLowerCase() || "";
    if (!query) {
      return state.nearbyUsers;
    }
    return state.nearbyUsers.filter((user) => user.username.toLowerCase().includes(query));
  }

  function activeChat() {
    return state.chats.find((chat) => chat.id === state.activeChatId) || null;
  }

  function nearbyById(userId) {
    return state.nearbyUsers.find((user) => user.id === userId) || null;
  }

  function nearbyRelationship(user) {
    const status = String(user?.relationshipStatus || "available").toLowerCase();
    const directChatId = String(user?.directChatId || "");
    const requestId = String(user?.requestId || "");
    return {
      status,
      directChatId,
      requestId,
      isConnected: status === "connected" && Boolean(directChatId),
      isPendingOutgoing: status === "pending_outgoing" && Boolean(requestId),
      isPendingIncoming: status === "pending_incoming" && Boolean(requestId),
      canRequest: status === "available" || !status || status === "unknown",
      label: status === "connected"
        ? "Already friends"
        : status === "pending_outgoing"
          ? "Request sent"
          : status === "pending_incoming"
            ? "Incoming request"
            : "Available"
    };
  }

  function directChatIdForNearbyUser(userId) {
    const nearby = nearbyById(userId);
    if (nearby?.directChatId) {
      return nearby.directChatId;
    }
    const chat = state.chats.find((item) => item.type !== "group" && (item.participantIds || []).includes(userId));
    return chat?.id || "";
  }

  function directPeer(detail) {
    if (!detail || !state.user) {
      return null;
    }
    const index = (detail.participantIds || []).findIndex((id) => id !== state.user.id);
    if (index === -1) {
      return null;
    }
    const id = detail.participantIds[index];
    return {
      id,
      username: detail.participantUsernames?.[index] || `User ${String(id).slice(0, 6)}`,
      online: Boolean(state.onlineUsers[id])
    };
  }

  function userName(userId, chatId) {
    if (!userId) {
      return "";
    }
    if (state.user && userId === state.user.id) {
      return state.user.username;
    }
    const detail = chatId ? state.chatDetails[chatId] : null;
    if (detail?.participantMap?.[userId]) {
      return detail.participantMap[userId];
    }
    const nearby = state.nearbyUsers.find((item) => item.id === userId);
    if (nearby) {
      return nearby.username;
    }
    for (const request of [...state.requests.incoming, ...state.requests.outgoing]) {
      if (request.senderId === userId) return request.senderUsername;
      if (request.receiverId === userId) return request.receiverUsername;
    }
    return `User ${String(userId).slice(0, 6)}`;
  }

  function homeFeatureData() {
    const profileState = state.profileDraft?.discoverable ? "Discoverable" : "Private";
    const lastSync = state.appStats.serverTime ? fmtAgo(state.appStats.serverTime) : "Live";
    const socketClosed = !state.socket || state.socket.readyState === WebSocket.CLOSED;
    const realtimeState = socketClosed
      ? "Offline"
      : (state.socketAuthed ? "Connected" : "Syncing");
    return [
      {
        view: "chats",
        eyebrow: "Conversations",
        title: "Chats",
        description: "Open one-to-one or group conversations in the dedicated chat page.",
        badge: state.appStats.unreadMessageCount ? `${state.appStats.unreadMessageCount} unread` : "Ready",
        actionLabel: state.appStats.unreadMessageCount ? "Review chats" : "Open chats"
      },
      {
        view: "nearby",
        eyebrow: "Discovery",
        title: "Nearby",
        description: "Browse approximate nearby users and consent states without exposing private details.",
        badge: `${state.nearbyUsers.length} visible`,
        actionLabel: "Browse nearby"
      },
      {
        view: "requests",
        eyebrow: "Consent",
        title: "Requests",
        description: "Accept or reject request-based chats before any conversation starts.",
        badge: state.appStats.pendingRequestCount ? `${state.appStats.pendingRequestCount} pending` : "Clear",
        actionLabel: "Review requests"
      },
      {
        view: "profile",
        eyebrow: "Privacy",
        title: "Profile",
        description: "Update your anonymous profile and privacy settings on a separate page.",
        badge: profileState,
        actionLabel: "Open profile"
      },
      {
        view: "security",
        eyebrow: "Trust",
        title: "Security center",
        description: "Review what stays public, what stays encrypted, and how consent is enforced.",
        badge: state.token ? "JWT active" : "Review",
        actionLabel: "Open trust center"
      },
      {
        view: "home",
        eyebrow: "Sync",
        title: "Live status",
        description: `Last refreshed ${lastSync}. The hub stays in sync with realtime updates.`,
        badge: realtimeState,
        actionLabel: "Refresh hub"
      }
    ];
  }

  function homeFeatureCards(compact = false) {
    return homeFeatureData().map((item, index) => renderHomeCard(item, index, compact)).join("");
  }

  function renderHomeCard(item, index, compact = false) {
    const count = String(index + 1).padStart(2, "0");
    const cardClass = compact ? "home-card compact" : "home-card";
    const actionAttrs = item.view === state.view && (item.view === "home" || item.view === "security")
      ? ` data-action="refresh-${item.view}"`
      : ` data-view="${item.view}"`;
    return `
      <button type="button" class="${cardClass}"${actionAttrs}>
        <span class="home-card-index">${escapeHtml(count)}</span>
        <div class="home-card-head">
          <span class="eyebrow">${escapeHtml(item.eyebrow)}</span>
          <span class="tag-pill">${escapeHtml(item.badge)}</span>
        </div>
        <strong>${escapeHtml(item.title)}</strong>
        <p>${escapeHtml(item.description)}</p>
        <span class="home-card-action">${escapeHtml(item.actionLabel)}</span>
      </button>
    `;
  }

  function securitySnapshot() {
    const user = state.profileDraft || state.user || {};
    const username = user.username ? `@${user.username}` : "Anonymous";
    const publicBadge = user.discoverable ? "Discoverable" : "Hidden";
    const privateBadge = "Encrypted";
    const consentBadge = "Required";
    const sessionBadge = state.token ? (state.socketAuthed ? "Live" : "Syncing") : "Signed out";
    const alertsBadge = state.notificationsEnabled ? "On" : "Optional";
    return {
      username,
      publicBadge,
      privateBadge,
      consentBadge,
      sessionBadge,
      publicItems: [
        { label: "Username", value: username },
        { label: "Nearby", value: user.discoverable ? "Visible to discovery" : "Hidden from discovery" },
        { label: "Distance", value: "Approximate only" }
      ],
      privateItems: [
        { label: "Email", value: "Private" },
        { label: "Location", value: "Exact coordinates stay private" },
        { label: "Messages", value: "Encrypted before storage" }
      ],
      consentItems: [
        { label: "New chat", value: "Request required" },
        { label: "Calls", value: "Permission required" },
        { label: "Files", value: "Only inside approved chats" }
      ],
      sessionItems: [
        { label: "Auth", value: state.token ? "JWT active" : "Signed out" },
        { label: "Socket", value: state.socketAuthed ? "Connected" : "Reconnecting" },
        { label: "Alerts", value: alertsBadge }
      ],
      pills: [
        "Consent before chat",
        "Encrypted before storage",
        "Approximate nearby only",
        "Separate pages"
      ],
      summaryLines: [
        `Public: ${username}, nearby visibility ${user.discoverable ? "on" : "off"}, and approximate distance labels only.`,
        "Private: email, exact location, and message content stay off the public surface; messages are encrypted before storage.",
        "Consent: direct chats start only after requests are accepted, and calls wait for permission.",
        `Session: ${state.token ? "JWT auth is active" : "the user is signed out"}, and realtime sync is ${state.socketAuthed ? "connected" : "not connected"}.`,
        "Pages: Home, Chats, Nearby, Requests, Profile, and Security each have their own page."
      ]
    };
  }

  function renderTrustCard(title, badge, description, items, headingTag = "h4") {
    const heading = headingTag === "h3" ? "h3" : "h4";
    return `
      <article class="detail-card trust-card">
        <div class="detail-title">
          <${heading}>${escapeHtml(title)}</${heading}>
          <span class="tag-pill">${escapeHtml(badge)}</span>
        </div>
        <p class="detail-note">${escapeHtml(description)}</p>
        <div class="detail-grid">
          ${items.map((item) => `<div class="row-between"><span class="muted">${escapeHtml(item.label)}</span><strong>${escapeHtml(item.value)}</strong></div>`).join("")}
        </div>
      </article>
    `;
  }

  function securitySummaryText() {
    const snapshot = securitySnapshot();
    return [
      "VeilChat privacy summary",
      ...snapshot.summaryLines
    ].join("\n");
  }

  async function copySecuritySummary() {
    const text = securitySummaryText();
    try {
      await copyText(text);
      showToast("Privacy summary copied", "The trust center summary is ready to share.", "success");
    } catch (error) {
      showToast("Copy unavailable", error.message || "Unable to copy the privacy summary.", "warning");
    }
  }

  function renderSecurityBody() {
    const snapshot = securitySnapshot();
    return `
      <div class="view-surface security-view">
        <section class="security-hero">
          <div class="security-hero-copy">
            <p class="eyebrow">Trust center</p>
            <h3>Privacy feels stronger when the rules stay visible.</h3>
            <p>
              VeilChat keeps identity anonymous, nearby discovery approximate, and conversations consent-based.
              This page shows exactly what stays public, what stays private, and how the current session is protected.
            </p>
            <div class="home-hero-actions">
              <button type="button" class="primary-button" data-action="copy-security-summary">Copy privacy summary</button>
              <button type="button" class="ghost-button" data-action="refresh-security">Refresh checks</button>
            </div>
            <div class="trust-strip">
              ${snapshot.pills.map((pill) => `<span class="trust-pill">${escapeHtml(pill)}</span>`).join("")}
            </div>
          </div>
          <div class="security-grid">
            ${renderTrustCard("Public footprint", snapshot.publicBadge, "What people can see before they connect.", snapshot.publicItems, "h3")}
            ${renderTrustCard("Private by default", snapshot.privateBadge, "Sensitive fields stay inside the account boundary.", snapshot.privateItems, "h3")}
            ${renderTrustCard("Consent gate", snapshot.consentBadge, "Requests and calls wait for permission before they open.", snapshot.consentItems, "h3")}
            ${renderTrustCard("Session health", snapshot.sessionBadge, "Realtime access, authentication, and alerts stay under control.", snapshot.sessionItems, "h3")}
          </div>
        </section>
        <section class="detail-card">
          <div class="detail-title">
            <h3>Separate pages, clear purpose</h3>
            <span class="tag-pill">One feature per page</span>
          </div>
          <p class="detail-note">
            Each major task gets its own page so people always know where they are and what state the app is in.
          </p>
          <div class="security-route-grid">
            ${homeFeatureCards(true)}
          </div>
        </section>
      </div>
    `;
  }

  function renderHomeBody() {
    const socketClosed = !state.socket || state.socket.readyState === WebSocket.CLOSED;
    const realtimeLabel = socketClosed
      ? "Offline"
      : (state.socketAuthed ? "Live" : "Syncing");
    const realtimeCopy = socketClosed
      ? "Realtime updates are currently offline."
      : (state.socketAuthed ? "Connected to live updates." : "Waiting for live connection.");
    return `
      <div class="view-surface home-view">
        <section class="home-hero">
          <div class="home-hero-copy">
            <p class="eyebrow">Feature hub</p>
            <h3>Start here, then move into a page built for one job at a time.</h3>
            <p>
              VeilChat keeps conversations, nearby discovery, requests, profile management, and trust checks separate so the app feels calm, clear, and easy to verify.
            </p>
            <div class="home-hero-actions">
              <button type="button" class="primary-button" data-view="chats">Open chats</button>
              <button type="button" class="ghost-button" data-view="nearby">Nearby users</button>
              <button type="button" class="ghost-button" data-view="security">Trust center</button>
              <button type="button" class="ghost-button" data-action="refresh-home">Refresh hub</button>
            </div>
            <div class="trust-strip">
              <span class="trust-pill">Consent before chat</span>
              <span class="trust-pill">Encrypted before storage</span>
              <span class="trust-pill">Approximate nearby only</span>
              <span class="trust-pill">Separate pages</span>
            </div>
          </div>
          <div class="home-stats">
            <article class="home-stat">
              <span>Unread chats</span>
              <strong>${escapeHtml(String(state.appStats.unreadMessageCount))}</strong>
              <p>Messages that still need attention.</p>
            </article>
            <article class="home-stat">
              <span>Nearby users</span>
              <strong>${escapeHtml(String(state.nearbyUsers.length))}</strong>
              <p>Approximate and privacy-preserving.</p>
            </article>
            <article class="home-stat">
              <span>Pending requests</span>
              <strong>${escapeHtml(String(state.appStats.pendingRequestCount))}</strong>
              <p>Consent is still required before chat.</p>
            </article>
            <article class="home-stat">
              <span>Realtime</span>
              <strong>${escapeHtml(realtimeLabel)}</strong>
              <p>${escapeHtml(realtimeCopy)}</p>
            </article>
          </div>
        </section>
        <div class="home-grid">
          ${homeFeatureCards()}
        </div>
      </div>
    `;
  }

  function renderViewTabs() {
    document.querySelectorAll(".view-tab").forEach((button) => {
      const view = button.dataset.view || "";
      const active = view === state.view;
      const label = button.dataset.label || button.textContent.trim() || view;
      let count = 0;
      if (view === "chats") {
        count = state.appStats.unreadMessageCount;
      } else if (view === "nearby") {
        count = state.nearbyUsers.length;
      } else if (view === "requests") {
        count = state.appStats.pendingRequestCount;
      }
      button.dataset.label = label;
      button.classList.toggle("active", active);
      button.setAttribute("aria-selected", active ? "true" : "false");
      button.innerHTML = `
        <span class="tab-label">${escapeHtml(label)}</span>
        ${count > 0 ? `<span class="tab-badge">${escapeHtml(count > 99 ? "99+" : String(count))}</span>` : ""}
      `;
    });
  }

  function renderSidebarControls() {
    if (state.view === "home") {
      dom.sidebarControls.innerHTML = `
        <button type="button" class="ghost-button" data-view="chats">Chats</button>
        <button type="button" class="ghost-button" data-view="nearby">Nearby</button>
        <button type="button" class="ghost-button" data-view="requests">Requests</button>
        <button type="button" class="ghost-button" data-view="security">Security</button>
        <button type="button" class="ghost-button" data-view="profile">Profile</button>
        <button type="button" class="ghost-button" data-action="refresh-home">Refresh hub</button>
      `;
      return;
    }
    if (state.view === "chats") {
      dom.sidebarControls.innerHTML = `
        <label class="field-group" style="flex:1; min-width: 160px;">
          <span>Search chats</span>
          <input type="search" placeholder="Search title or preview" value="${escapeHtml(state.chatSearch || "")}" data-action="chat-search" />
        </label>
        <button type="button" class="ghost-button" data-action="refresh-chats">Refresh</button>
        <button type="button" class="ghost-button" data-action="go-nearby">New group</button>
      `;
      return;
    }
    if (state.view === "nearby") {
      dom.sidebarControls.innerHTML = `
        <label class="field-group" style="flex:1; min-width: 160px;">
          <span>Search nearby</span>
          <input type="search" placeholder="Filter by username" value="${escapeHtml(state.nearbyFilter || "")}" data-action="nearby-search" />
        </label>
        <label class="field-group" style="min-width: 140px;">
          <span>Radius: ${escapeHtml(String(state.nearbyRadius))} km</span>
          <input type="range" min="1" max="100" value="${escapeHtml(String(state.nearbyRadius))}" data-action="nearby-radius" />
        </label>
        <button type="button" class="ghost-button" data-action="refresh-nearby">Refresh</button>
      `;
      return;
    }
    if (state.view === "requests") {
      dom.sidebarControls.innerHTML = `
        <button type="button" class="ghost-button ${state.requestTab === "incoming" ? "active" : ""}" data-action="request-tab" data-request-tab="incoming">Incoming</button>
        <button type="button" class="ghost-button ${state.requestTab === "outgoing" ? "active" : ""}" data-action="request-tab" data-request-tab="outgoing">Outgoing</button>
        <button type="button" class="ghost-button" data-action="refresh-requests">Refresh</button>
      `;
      return;
    }
    if (state.view === "security") {
      dom.sidebarControls.innerHTML = `
        <button type="button" class="ghost-button" data-action="copy-security-summary">Copy summary</button>
        <button type="button" class="ghost-button" data-action="refresh-security">Refresh</button>
        <button type="button" class="ghost-button" data-view="home">Home</button>
        <button type="button" class="ghost-button" data-view="chats">Chats</button>
        <button type="button" class="ghost-button" data-view="nearby">Nearby</button>
        <button type="button" class="ghost-button" data-view="requests">Requests</button>
        <button type="button" class="ghost-button" data-view="profile">Profile</button>
      `;
      return;
    }
    dom.sidebarControls.innerHTML = `
      <button type="button" class="ghost-button" data-action="fill-profile-location">Use browser location</button>
      <button type="button" class="ghost-button" data-action="refresh-profile">Refresh</button>
    `;
  }

  function renderSidebarList() {
    if (state.view === "home") {
      dom.sidebarList.innerHTML = homeFeatureCards(true);
      return;
    }
    if (state.view === "chats") {
      const chats = filteredChats();
      dom.sidebarList.innerHTML = chats.length ? chats.map(renderChatCard).join("") : sidebarEmpty("No chats yet", "Nearby discovery and accepted requests will populate this area.");
      return;
    }
    if (state.view === "nearby") {
      if (state.nearbyError) {
        dom.sidebarList.innerHTML = sidebarEmpty("Location required", state.nearbyError);
        return;
      }
      const users = filteredNearby();
      dom.sidebarList.innerHTML = users.length ? users.map(renderNearbyCard).join("") : sidebarEmpty("No nearby users", "Try a larger radius or enable discoverable mode.");
      return;
    }
    if (state.view === "requests") {
      const requests = state.requestTab === "incoming" ? state.requests.incoming : state.requests.outgoing;
      dom.sidebarList.innerHTML = requests.length ? requests.map(renderRequestCard).join("") : sidebarEmpty("No requests", "Requests you send and receive will show up here.");
      return;
    }
    if (state.view === "security") {
      const snapshot = securitySnapshot();
      dom.sidebarList.innerHTML = [
        renderTrustCard("Public footprint", snapshot.publicBadge, "What other people can see before they connect.", snapshot.publicItems),
        renderTrustCard("Consent rules", snapshot.consentBadge, "How requests and calls stay permission-based.", snapshot.consentItems),
        renderTrustCard("Session health", snapshot.sessionBadge, "How the current browser session stays protected.", snapshot.sessionItems)
      ].join("");
      return;
    }
    dom.sidebarList.innerHTML = renderProfileCard();
  }

  function renderContentHeader() {
    if (state.view === "home") {
      const unreadCount = state.appStats.unreadMessageCount;
      const pendingCount = state.appStats.pendingRequestCount;
      const nearbyCount = state.nearbyUsers.length;
      dom.contentHeader.innerHTML = `
        <div class="panel-title">
          <p class="eyebrow">Home</p>
          <h2>Feature hub</h2>
          <span class="muted">Pick one dedicated page at a time so the interface stays calm, predictable, and easy to trust.</span>
        </div>
        <div class="chat-toolbar">
          <span class="tag-pill">${escapeHtml(String(unreadCount))} unread</span>
          <span class="tag-pill">${escapeHtml(String(nearbyCount))} nearby</span>
          <span class="tag-pill">${escapeHtml(String(pendingCount))} requests</span>
        </div>
      `;
      return;
    }
    if (state.view === "security") {
      const snapshot = securitySnapshot();
      dom.contentHeader.innerHTML = `
        <div class="panel-title">
          <p class="eyebrow">Trust center</p>
          <h2>Privacy, consent, and session health</h2>
          <span class="muted">See what stays public, what stays private, and what requires permission.</span>
        </div>
        <div class="chat-toolbar">
          <span class="tag-pill">Public: ${escapeHtml(snapshot.publicBadge)}</span>
          <span class="tag-pill">Storage: ${escapeHtml(snapshot.privateBadge)}</span>
          <span class="tag-pill">Consent: ${escapeHtml(snapshot.consentBadge)}</span>
          <span class="tag-pill">Session: ${escapeHtml(snapshot.sessionBadge)}</span>
        </div>
      `;
      return;
    }
    if (state.view === "chats") {
      const chat = activeChat();
      if (!chat) {
        dom.contentHeader.innerHTML = `
          <div class="panel-title">
            <p class="eyebrow">Chats</p>
            <h2>Select a conversation</h2>
            <span class="muted">Open a chat from the sidebar or discover someone nearby.</span>
          </div>
        `;
        return;
      }
      const detail = state.chatDetails[chat.id];
      const peer = directPeer(detail);
      const title = chat.type === "group" ? (chat.title || "Group chat") : (chat.title || peer?.username || "Chat");
      dom.contentHeader.innerHTML = `
        <div class="panel-title">
          <p class="eyebrow">Chat</p>
          <h2>${escapeHtml(title)}</h2>
          <span class="muted">${escapeHtml(chat.type === "group" ? `${detail?.participantIds?.length || 0} participants` : (peer?.online ? "Online" : "Offline"))}</span>
        </div>
        <div class="chat-toolbar">
          ${chat.type !== "group" ? `
            <button type="button" class="ghost-button" data-action="start-audio-call">Audio call</button>
            <button type="button" class="ghost-button" data-action="start-video-call">Video call</button>
            <button type="button" class="ghost-button" data-action="block-user">Block</button>
            <button type="button" class="ghost-button" data-action="report-user">Report</button>
          ` : ""}
          <button type="button" class="ghost-button" data-action="clear-chat">Clear chat</button>
        </div>
      `;
      return;
    }
    if (state.view === "nearby") {
      dom.contentHeader.innerHTML = `
        <div class="panel-title">
          <p class="eyebrow">Nearby</p>
          <h2>People close to you</h2>
          <span class="muted">Only usernames and approximate distances are shown.</span>
        </div>
        <div class="chat-toolbar">
          <span class="tag-pill">${escapeHtml(String(state.nearbyUsers.length))} visible</span>
          <span class="tag-pill">${escapeHtml(String(state.groupSelection.size))} selected for group</span>
        </div>
      `;
      return;
    }
    if (state.view === "requests") {
      const requestCount = state.requestTab === "incoming" ? state.requests.incoming.length : state.requests.outgoing.length;
      dom.contentHeader.innerHTML = `
        <div class="panel-title">
          <p class="eyebrow">Requests</p>
          <h2>${escapeHtml(state.requestTab === "incoming" ? "Incoming chat requests" : "Outgoing chat requests")}</h2>
          <span class="muted">Consent-based chat starts here.</span>
        </div>
        <div class="chat-toolbar">
          <span class="tag-pill">${escapeHtml(String(requestCount))} ${requestCount === 1 ? "request" : "requests"}</span>
        </div>
      `;
      return;
    }
    dom.contentHeader.innerHTML = `
      <div class="panel-title">
        <p class="eyebrow">Profile</p>
        <h2>Your private profile</h2>
        <span class="muted">Only your username is public. Email and coordinates stay private.</span>
      </div>
    `;
  }

  function renderContentBody() {
    const focusSnapshot = captureComposerFocus();
    if (state.view === "home") {
      dom.contentBody.innerHTML = renderHomeBody();
      restoreComposerFocus(focusSnapshot);
      return;
    }
    if (state.view === "chats") {
      const chat = activeChat();
      dom.contentBody.innerHTML = chat ? renderChatBody(chat) : emptyPanel("Pick a conversation", "Choose a chat from the sidebar or go to Nearby to send a request.");
      if (chat) {
        scrollToBottom(true);
      }
      restoreComposerFocus(focusSnapshot);
      return;
    }
    if (state.view === "nearby") {
      dom.contentBody.innerHTML = renderNearbyBody();
      restoreComposerFocus(focusSnapshot);
      return;
    }
    if (state.view === "security") {
      dom.contentBody.innerHTML = renderSecurityBody();
      restoreComposerFocus(focusSnapshot);
      return;
    }
    if (state.view === "requests") {
      dom.contentBody.innerHTML = renderRequestsBody();
      restoreComposerFocus(focusSnapshot);
      return;
    }
    dom.contentBody.innerHTML = renderProfileBody();
    restoreComposerFocus(focusSnapshot);
  }

  function captureComposerFocus() {
    const input = document.getElementById("composer-input");
    const active = document.activeElement;
    if (!(active instanceof HTMLElement) || !input || active !== input) {
      return null;
    }
    return {
      chatId: activeChat()?.id || "",
      selectionStart: typeof input.selectionStart === "number" ? input.selectionStart : null,
      selectionEnd: typeof input.selectionEnd === "number" ? input.selectionEnd : null
    };
  }

  function restoreComposerFocus(snapshot) {
    if (!snapshot?.chatId || state.view !== "chats" || snapshot.chatId !== state.activeChatId) {
      return;
    }
    focusComposerInput(snapshot.chatId, snapshot.selectionStart, snapshot.selectionEnd);
  }

  function focusComposerInput(chatId, selectionStart = null, selectionEnd = null) {
    if (!chatId || state.view !== "chats" || chatId !== state.activeChatId) {
      return;
    }
    const input = document.getElementById("composer-input");
    if (!(input instanceof HTMLTextAreaElement)) {
      return;
    }
    requestAnimationFrame(() => {
      try {
        input.focus({ preventScroll: true });
        if (selectionStart !== null && selectionEnd !== null) {
          input.setSelectionRange(selectionStart, selectionEnd);
        }
      } catch {
        try {
          input.focus();
        } catch {}
      }
    });
  }

  function renderChatBody(chat) {
    const detail = state.chatDetails[chat.id];
    const peer = directPeer(detail);
    const messages = (state.messagesByChat[chat.id] || []).slice().sort((a, b) => timeValue(a.sentAt) - timeValue(b.sentAt));
    const typing = typingLine(chat.id);
    const replyDraft = state.replyDrafts[chat.id] || null;
    const loadMore = state.pagerByChat[chat.id]?.hasMore ? `<div class="load-more-wrap"><button type="button" class="ghost-button" data-action="load-more-messages" data-chat-id="${chat.id}">Load earlier messages</button></div>` : "";
    return `
      <div class="chat-panel">
        <div id="message-list" class="message-list">
          ${loadMore}
          ${messages.length ? messages.map((message) => renderMessage(message, chat.id)).join("") : emptyPanel("No messages yet", "Say hello to start this conversation.")}
        </div>
        <div id="typing-line" class="typing-line">${escapeHtml(typing)}</div>
        ${replyDraft ? renderReplyDraft(chat.id, replyDraft) : ""}
        <form id="composer-form" class="composer">
          <div class="composer-row">
            <button type="button" class="icon-button" data-action="toggle-emoji-panel">😊</button>
            <button type="button" class="icon-button" data-action="attach-file">📎</button>
            <textarea id="composer-input" class="composer-textarea" placeholder="Write a message..." rows="1">${escapeHtml(state.messageDrafts[chat.id] || "")}</textarea>
            <button type="submit" class="primary-button">Send</button>
          </div>
          ${state.pendingFile ? renderPendingFileChip() : ""}
          <div id="emoji-panel" class="emoji-panel hidden">
            ${QUICK_EMOJIS.map((emoji) => `<button type="button" class="emoji-button" data-action="insert-emoji" data-emoji="${emoji}">${emoji}</button>`).join("")}
          </div>
        </form>
      </div>
    `;
  }

  function renderNearbyBody() {
    if (state.nearbyError) {
      return emptyPanel("Set your location first", state.nearbyError);
    }
    const selected = nearbyById(state.selectedNearbyUserId);
    const relationship = nearbyRelationship(selected);
    const selectedNames = [...state.groupSelection].map((id) => nearbyById(id)?.username).filter(Boolean);
    const selectedTitle = selected ? `@${escapeHtml(selected.username)}` : "Select a nearby user";
    const selectedCopy = !selected
      ? "Click a user card to start a request or build a group."
      : relationship.isConnected
        ? `You are already connected with @${selected.username}. Open the private chat instead of sending a new request.`
        : relationship.isPendingOutgoing
          ? `Your request to @${selected.username} is waiting for acceptance.`
          : relationship.isPendingIncoming
            ? `@${selected.username} already sent you a request. Review it in Requests.`
            : selected.online
              ? "Online right now."
              : "Offline right now.";
    const connectedChatId = relationship.directChatId || (selected ? directChatIdForNearbyUser(selected.id) : "");
    const requestAction = !selected || relationship.canRequest
      ? ""
      : relationship.isConnected
        ? `<div class="modal-actions"><button type="button" class="primary-button" data-action="open-connected-chat" data-user-id="${escapeHtml(selected.id)}" data-chat-id="${escapeHtml(connectedChatId)}">Open chat</button></div>`
        : `<div class="modal-actions"><button type="button" class="primary-button" data-action="open-request-detail" data-user-id="${escapeHtml(selected.id)}" data-request-id="${escapeHtml(relationship.requestId)}" data-request-tab="${relationship.isPendingIncoming ? "incoming" : "outgoing"}">View request</button></div>`;
    return `
      <div class="view-surface">
        <div class="detail-card">
          <div class="detail-title">
            <h3>${selectedTitle}</h3>
            <span class="tag-pill">${selected ? escapeHtml(selected.distanceLabel) : "Approximate only"}</span>
          </div>
          <p class="detail-note">${escapeHtml(selectedCopy)}</p>
        </div>
        <div class="detail-card">
          <div class="detail-title">
            <h3>${selected ? (relationship.canRequest ? "Send chat request" : "Connection status") : "Send chat request"}</h3>
            <span class="tag-pill">${selected ? escapeHtml(relationship.label) : "Choose someone first"}</span>
          </div>
          ${selected && relationship.canRequest ? `
            <form id="request-form" class="details-grid">
              <label>
                <span>Intro message</span>
                <textarea name="message" required>${escapeHtml(state.requestIntro)}</textarea>
              </label>
              <div class="row-between">
                <span class="muted">Request will go to @${escapeHtml(selected.username)}</span>
                <button type="submit" class="primary-button">Send request</button>
              </div>
            </form>
          ` : selected ? `
            <div class="details-grid">
              <p class="muted">${escapeHtml(selectedCopy)}</p>
              ${requestAction}
            </div>
          ` : `
            <form id="request-form" class="details-grid">
              <label>
                <span>Intro message</span>
                <textarea name="message" required>${escapeHtml(state.requestIntro)}</textarea>
              </label>
              <div class="row-between">
                <span class="muted">No user selected</span>
                <button type="submit" class="primary-button" disabled>Send request</button>
              </div>
            </form>
          `}
        </div>
        <div class="detail-card">
          <div class="detail-title">
            <h3>Create group chat</h3>
            <span class="tag-pill">${escapeHtml(String(state.groupSelection.size))} selected</span>
          </div>
          <form id="group-form" class="details-grid">
            <label>
              <span>Group title</span>
              <input type="text" name="title" value="${escapeHtml(state.groupTitle)}" placeholder="Weekend plans" required />
            </label>
            <div class="group-chip-wrap">
              ${selectedNames.length ? selectedNames.map((name) => `<span class="group-chip">@${escapeHtml(name)}</span>`).join("") : `<span class="muted">Pick users from the sidebar to add them here.</span>`}
            </div>
            <div class="row-between">
              <span class="muted">Group chats include you automatically.</span>
              <button type="submit" class="primary-button" ${state.groupSelection.size ? "" : "disabled"}>Create group</button>
            </div>
          </form>
        </div>
      </div>
    `;
  }

  function renderRequestsBody() {
    const list = state.requestTab === "incoming" ? state.requests.incoming : state.requests.outgoing;
    const request = list.find((item) => item.id === state.selectedRequestId) || list[0] || null;
    if (!request) {
      return emptyPanel("No requests", "Requests you send and receive will show up here.");
    }
    const incoming = state.requestTab === "incoming";
    return `
      <div class="view-surface">
        <div class="detail-card">
          <div class="detail-title">
            <h3>@${escapeHtml(incoming ? request.senderUsername : request.receiverUsername)}</h3>
            <span class="tag-pill">${escapeHtml(request.status)}</span>
          </div>
          <p class="detail-note">${escapeHtml(request.message || "No intro message provided.")}</p>
          <div class="detail-grid">
            <div class="row-between"><span class="muted">Created</span><strong>${fmtDateTime(request.createdAt)}</strong></div>
            <div class="row-between"><span class="muted">Chat</span><strong>${request.chatId ? escapeHtml(request.chatId) : "Not created yet"}</strong></div>
          </div>
          ${incoming && request.status === "pending" ? `
            <div class="modal-actions">
              <button type="button" class="primary-button" data-action="accept-request" data-request-id="${request.id}">Accept</button>
              <button type="button" class="ghost-button" data-action="reject-request" data-request-id="${request.id}">Reject</button>
            </div>
          ` : ""}
        </div>
      </div>
    `;
  }

  function renderProfileBody() {
    const user = state.profileDraft;
    if (!user) {
      return emptyPanel("No profile loaded", "Try signing in again.");
    }
    return `
      <div class="view-surface">
        <div class="detail-card">
          <div class="detail-title">
            <h3>@${escapeHtml(user.username)}</h3>
            <span class="tag-pill">${escapeHtml(user.role)}</span>
          </div>
          <p class="detail-note">${escapeHtml(user.bio || "No bio yet.")}</p>
          <div class="detail-grid">
            <div class="row-between"><span class="muted">Email</span><strong>${escapeHtml(user.email)}</strong></div>
            <div class="row-between"><span class="muted">Discoverable</span><strong>${user.discoverable ? "Yes" : "No"}</strong></div>
            <div class="row-between"><span class="muted">Location</span><strong>${user.latitude !== null && user.latitude !== undefined ? "Set" : "Missing"}</strong></div>
          </div>
        </div>
        <div class="detail-card">
          <div class="detail-title">
            <h3>Update profile</h3>
            <span class="tag-pill">Private fields stay private</span>
          </div>
          <form id="profile-form" class="details-grid">
            <label><span>Username</span><input type="text" name="username" minlength="3" maxlength="32" value="${escapeHtml(user.username)}" required></label>
            <label><span>Bio</span><textarea name="bio">${escapeHtml(user.bio)}</textarea></label>
            <label><span>Avatar URL</span><input type="url" name="avatarUrl" value="${escapeHtml(user.avatarUrl)}" placeholder="https://..."></label>
            <label class="check-row"><input type="checkbox" name="discoverable" ${user.discoverable ? "checked" : ""}><span>Let nearby users find me</span></label>
            <div class="row-between"><span class="muted">Only your username is public to others.</span><button type="submit" class="primary-button">Save profile</button></div>
          </form>
        </div>
        <div class="detail-card">
          <div class="detail-title">
            <h3>Update location</h3>
            <span class="tag-pill">Approximate distance only</span>
          </div>
          <form id="location-form" class="details-grid">
            <div class="two-col">
              <label><span>Latitude</span><input type="number" step="any" name="latitude" value="${escapeHtml(valueOrEmpty(user.latitude))}" required></label>
              <label><span>Longitude</span><input type="number" step="any" name="longitude" value="${escapeHtml(valueOrEmpty(user.longitude))}" required></label>
            </div>
            <label class="check-row"><input type="checkbox" name="discoverable" ${user.discoverable ? "checked" : ""}><span>Allow nearby discovery</span></label>
            <div class="row-between"><button type="button" class="ghost-button" data-action="fill-profile-location">Use browser location</button><button type="submit" class="primary-button">Save location</button></div>
          </form>
        </div>
      </div>
    `;
  }

  function renderChatCard(chat) {
    const active = chat.id === state.activeChatId ? "active" : "";
    return `
      <article class="chat-item ${active}" data-action="open-chat" data-chat-id="${chat.id}">
        <div class="row-between">
          <h4>${escapeHtml(chat.title || "Chat")}</h4>
          ${chat.unreadCount ? `<span class="count-badge">${escapeHtml(String(chat.unreadCount))}</span>` : ""}
        </div>
        <div class="chat-preview">${escapeHtml(chat.lastMessagePreview || "No messages yet")}</div>
        <div class="row-between">
          <span class="muted">${escapeHtml(chat.type === "group" ? "Group" : "Direct")}</span>
          <span class="muted">${fmtAgo(chat.lastActivityAt)}</span>
        </div>
      </article>
    `;
  }

  function renderNearbyCard(user) {
    const active = user.id === state.selectedNearbyUserId ? "active" : "";
    const selected = state.groupSelection.has(user.id);
    const relationship = nearbyRelationship(user);
    const primaryAction = relationship.isConnected
      ? `<button type="button" class="tiny-button" data-action="open-connected-chat" data-user-id="${user.id}" data-chat-id="${escapeHtml(relationship.directChatId || directChatIdForNearbyUser(user.id))}">Open chat</button>`
      : relationship.requestId
        ? `<button type="button" class="tiny-button" data-action="open-request-detail" data-user-id="${user.id}" data-request-id="${escapeHtml(relationship.requestId)}" data-request-tab="${relationship.isPendingIncoming ? "incoming" : "outgoing"}">View request</button>`
        : `<button type="button" class="tiny-button" data-action="open-request-target" data-user-id="${user.id}">Send request</button>`;
    return `
      <article class="user-card ${active}" data-action="select-nearby" data-user-id="${user.id}">
        <div class="row-between">
          <h4>@${escapeHtml(user.username)}</h4>
          <span class="presence-dot ${user.online ? "online" : "offline"}"></span>
        </div>
        <div class="row-between">
          <span class="muted">${escapeHtml(user.distanceLabel)}</span>
          <span class="tag-pill">${escapeHtml(relationship.label)}</span>
        </div>
        <div class="modal-actions">
          <button type="button" class="tiny-button" data-action="toggle-group-user" data-user-id="${user.id}">${selected ? "Remove from group" : "Select for group"}</button>
          ${primaryAction}
        </div>
      </article>
    `;
  }

  function renderRequestCard(request) {
    const active = request.id === state.selectedRequestId ? "active" : "";
    const peer = state.requestTab === "incoming" ? request.senderUsername : request.receiverUsername;
    return `
      <article class="request-card ${active}" data-action="select-request" data-request-id="${request.id}">
        <div class="row-between">
          <h4>@${escapeHtml(peer)}</h4>
          <span class="tag-pill">${escapeHtml(request.status)}</span>
        </div>
        <p class="muted">${escapeHtml(request.message || "No message")}</p>
        <div class="row-between">
          <span class="muted">${fmtAgo(request.createdAt)}</span>
          ${state.requestTab === "incoming" && request.status === "pending" ? `<span class="muted">Tap to accept or reject</span>` : ""}
        </div>
      </article>
    `;
  }

  function renderProfileCard() {
    if (!state.user) {
      return sidebarEmpty("No profile", "Sign in again to load your account.");
    }
    return `
      <article class="profile-card">
        <div class="row-between">
          <div>
            <h4>@${escapeHtml(state.user.username)}</h4>
            <p class="muted">${escapeHtml(state.user.role || "user")}</p>
          </div>
          <span class="presence-dot ${state.user.online ? "online" : "offline"}"></span>
        </div>
        <div class="detail-grid">
          <div class="row-between"><span class="muted">Email</span><strong>${escapeHtml(state.user.email || "")}</strong></div>
          <div class="row-between"><span class="muted">Location</span><strong>${state.user.latitude !== null && state.user.latitude !== undefined ? "Set" : "Missing"}</strong></div>
          <div class="row-between"><span class="muted">Discoverable</span><strong>${state.user.discoverable ? "Yes" : "No"}</strong></div>
        </div>
      </article>
    `;
  }

  function renderMessage(message, chatId) {
    const mine = state.user && message.senderId === state.user.id;
    const status = mine ? renderStatus(message.status) : "";
    const reactions = Array.isArray(message.reactions) && message.reactions.length
      ? `<div class="reaction-strip">${message.reactions.map((reaction) => `<span class="reaction-chip">${escapeHtml(reaction)}</span>`).join("")}</div>`
      : "";
    return `
      <article class="message-row ${mine ? "mine" : ""}" data-message-id="${message.id}">
        <div class="message-card">
          ${mine ? "" : `<strong>${escapeHtml(message.senderUsername || "User")}</strong>`}
          ${message.replyToMessageId ? renderReplyPreview(message) : ""}
          ${renderAttachment(message)}
          ${message.content ? `<p class="message-text">${escapeHtml(message.content)}</p>` : ""}
          ${reactions}
          <div class="message-meta">
            <span>${fmtTime(message.sentAt)}</span>
            <span>${status}</span>
          </div>
          <div class="message-tools">
            <button type="button" class="tiny-button" data-action="reply-message" data-chat-id="${chatId}" data-message-id="${message.id}">Reply</button>
          </div>
          <div class="message-actions">
            ${QUICK_EMOJIS.map((emoji) => `<button type="button" class="reaction-button" data-action="react-message" data-message-id="${message.id}" data-emoji="${emoji}">${emoji}</button>`).join("")}
          </div>
        </div>
      </article>
    `;
  }

  function renderReplyPreview(message) {
    const sender = message.replyToSenderUsername || "User";
    const summary = truncate(message.replyToContent || "Original message", 120);
    const time = message.replyToSentAt ? fmtTime(message.replyToSentAt) : "";
    return `
      <div class="reply-preview">
        <span>Reply to @${escapeHtml(sender)}</span>
        <strong>${escapeHtml(summary)}</strong>
        ${time ? `<small>${escapeHtml(time)}</small>` : ""}
      </div>
    `;
  }

  function renderReplyDraft(chatId, message) {
    const sender = message?.senderUsername || "User";
    const summary = truncate(replyTargetText(message), 120);
    return `
      <div class="reply-banner">
        <div class="reply-banner-copy">
          <span>Replying to @${escapeHtml(sender)}</span>
          <p>${escapeHtml(summary)}</p>
        </div>
        <button type="button" class="tiny-button" data-action="clear-reply" data-chat-id="${chatId}">Cancel</button>
      </div>
    `;
  }

  function replyTargetText(message) {
    if (!message) {
      return "";
    }
    if (String(message.content || "").trim()) {
      return message.content;
    }
    if (String(message.fileName || "").trim()) {
      return `Attachment: ${message.fileName}`;
    }
    return "Attachment";
  }

  async function selectReplyTarget(chatId, messageId) {
    if (!chatId || !messageId) {
      return;
    }
    const messages = state.messagesByChat[chatId] || [];
    const source = messages.find((item) => item.id === messageId);
    if (!source) {
      return;
    }
    state.replyDrafts[chatId] = source;
    if (state.page !== "dashboard") {
      navigateToDashboardPage();
      return;
    }
    if (state.view !== "chats" || state.activeChatId !== chatId) {
      state.view = "chats";
      state.activeChatId = chatId;
    }
    renderApp();
    focusComposerInput(chatId);
  }

  function clearReplyTarget(chatId) {
    if (!chatId) {
      return;
    }
    delete state.replyDrafts[chatId];
    if (state.view === "chats" && state.activeChatId === chatId) {
      renderContentBody();
      focusComposerInput(chatId);
    }
  }

  function renderAttachment(message) {
    if (!message.fileUrl) {
      return "";
    }
    const url = escapeHtml(message.fileUrl);
    const name = escapeHtml(message.fileName || "Attachment");
    const mime = (message.mimeType || "").toLowerCase();
    if (mime.startsWith("image/")) {
      return `<a class="attachment" href="${url}" target="_blank" rel="noreferrer"><img src="${url}" alt="${name}"></a>`;
    }
    if (mime.startsWith("video/")) {
      return `<a class="attachment" href="${url}" target="_blank" rel="noreferrer"><video controls src="${url}"></video></a>`;
    }
    return `<a class="attachment" href="${url}" target="_blank" rel="noreferrer"><div class="attachment-preview"><div class="attachment-icon">${escapeHtml((message.fileName || "FILE").split(".").pop().slice(0, 4).toUpperCase())}</div><div><strong>${name}</strong><div class="muted">${escapeHtml(mime || "document")}</div></div></div></a>`;
  }

  function renderStatus(status) {
    const value = String(status || "").toLowerCase();
    if (value === "read") return "✓✓ Read";
    if (value === "delivered") return "✓✓ Delivered";
    return "✓ Sent";
  }

  function renderPendingFileChip() {
    if (!state.pendingFile) return "";
    return `<div class="file-chip"><span>Attached:</span><strong>${escapeHtml(state.pendingFile.name)}</strong><button type="button" class="tiny-button" data-action="clear-pending-file">Remove</button></div>`;
  }

  function typingLine(chatId) {
    const map = state.typingByChat[chatId] || {};
    const names = Object.entries(map)
      .filter(([userId, active]) => active && userId !== state.user?.id)
      .map(([userId]) => userName(userId, chatId));
    if (!names.length) return "";
    if (names.length === 1) return `${names[0]} is typing...`;
    return `${names.slice(0, 2).join(", ")} are typing...`;
  }

  function sidebarEmpty(title, description) {
    return `<article class="empty-card"><h3>${escapeHtml(title)}</h3><p>${escapeHtml(description)}</p></article>`;
  }

  function emptyPanel(title, description) {
    return `<div class="panel-empty"><div class="empty-card"><h3>${escapeHtml(title)}</h3><p>${escapeHtml(description)}</p></div></div>`;
  }

  function valueOrEmpty(value) {
    return value === null || value === undefined ? "" : String(value);
  }

  function timeValue(value) {
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? 0 : date.getTime();
  }

  function mergeMessages(a, b) {
    const map = new Map();
    [...(a || []), ...(b || [])].forEach((item) => {
      if (item?.id) map.set(item.id, item);
    });
    return [...map.values()];
  }

  async function sendRequest() {
    const targetId = state.selectedNearbyUserId;
    const message = (state.requestIntro || "").trim();
    if (!targetId) throw new Error("Select a nearby user first.");
    if (!message) throw new Error("A short intro message is required.");
    const target = nearbyById(targetId);
    const relationship = nearbyRelationship(target);
    if (!relationship.canRequest) {
      if (relationship.isConnected && relationship.directChatId) {
        showToast("Chat already exists", "Opening the existing private chat instead.", "info");
        await openNearbyChat(targetId, relationship.directChatId);
        return;
      }
      if (relationship.requestId) {
        showToast("Request already exists", "Opening the existing request instead.", "info");
        await openNearbyRequest(targetId, relationship.requestId, relationship.isPendingIncoming ? "incoming" : "outgoing");
        return;
      }
      throw new Error("This nearby user already has a relationship with you.");
    }
    const request = await apiRequest("/api/chat-requests", {
      method: "POST",
      body: JSON.stringify({ receiverId: targetId, message })
    });
    showToast("Request sent", "Your chat request is waiting for acceptance.", "success");
    if (request && typeof request === "object") {
      state.requests.outgoing = [request, ...state.requests.outgoing.filter((item) => item.id !== request.id)];
    }
    state.requestTab = "outgoing";
    state.selectedRequestId = request?.id || "";
    queuePendingRequest(state.selectedRequestId, state.requestTab);
    switchView("requests");
  }

  async function openNearbyChat(userId, chatId = "") {
    const targetChatId = chatId || directChatIdForNearbyUser(userId);
    if (!targetChatId) {
      showToast("Chat unavailable", "No direct chat exists for this nearby user yet.", "warning");
      return;
    }
    if (state.page === "dashboard") {
      await openChat(targetChatId);
      return;
    }
    queuePendingChat(targetChatId);
    switchView("chats");
  }

  async function openNearbyRequest(userId, requestId = "", requestTab = "incoming") {
    const targetRequestId = requestId || nearbyRelationship(nearbyById(userId)).requestId;
    if (!targetRequestId) {
      showToast("Request unavailable", "No request exists for this nearby user.", "warning");
      return;
    }
    state.requestTab = requestTab === "outgoing" ? "outgoing" : "incoming";
    state.selectedRequestId = targetRequestId;
    if (state.page === "dashboard") {
      state.view = "requests";
      renderApp();
      return;
    }
    queuePendingRequest(targetRequestId, state.requestTab);
    switchView("requests");
  }

  async function acceptRequest(requestId) {
    const chat = await apiRequest(`/api/chat-requests/${encodeURIComponent(requestId)}/accept`, { method: "POST" });
    showToast("Chat created", "The request was accepted.", "success");
    if (chat?.id) {
      queuePendingChat(chat.id);
    }
    queueFlashToast("Chat ready", "The accepted request moved into your chats.", "success");
    navigateToDashboardPage();
  }

  async function rejectRequest(requestId) {
    await apiRequest(`/api/chat-requests/${encodeURIComponent(requestId)}/reject`, { method: "POST" });
    showToast("Request rejected", "The sender has been notified.", "info");
    await loadRequests();
  }

  async function createGroupChat() {
    const title = (state.groupTitle || "").trim();
    if (!title) throw new Error("Group title is required.");
    if (!state.groupSelection.size) throw new Error("Select at least one nearby user.");
    const chat = await apiRequest("/api/chats/group", {
      method: "POST",
      body: JSON.stringify({ title, participantIds: [...state.groupSelection] })
    });
    state.groupSelection.clear();
    state.groupTitle = "";
    showToast("Group created", "Your group chat is ready.", "success");
    await loadChats();
    if (chat?.id) await openChat(chat.id);
  }

  async function sendMessage() {
    const chat = activeChat();
    if (!chat) return;
    const draft = state.messageDrafts[chat.id] || "";
    if (!draft.trim() && !state.pendingFile) return;
    const replyDraft = state.replyDrafts[chat.id] || null;
    let file = null;
    if (state.pendingFile) {
      file = await uploadFile(state.pendingFile);
    }
    const payload = {
      chatId: chat.id,
      content: draft.trim(),
      fileUrl: file?.url || "",
      fileName: file?.fileName || "",
      mimeType: file?.mimeType || "",
      replyToMessageId: replyDraft?.id || ""
    };
    const live = sendSocketEvent("send.message", payload);
    if (!live) {
      const message = await apiRequest(`/api/chats/${encodeURIComponent(chat.id)}/messages`, {
        method: "POST",
        body: JSON.stringify(payload)
      });
      applyIncomingMessage(message);
    }
    state.messageDrafts[chat.id] = "";
    delete state.replyDrafts[chat.id];
    state.pendingFile = null;
    if (dom.fileInput) {
      dom.fileInput.value = "";
    }
    stopTyping(chat.id);
    renderContentBody();
    focusComposerInput(chat.id);
  }

  async function uploadFile(file) {
    const form = new FormData();
    form.append("file", file);
    return apiRequest("/api/upload", { method: "POST", body: form });
  }

  async function updateProfile() {
    const form = document.getElementById("profile-form");
    const data = readFormData(form);
    state.user = await apiRequest("/api/auth/profile", {
      method: "PUT",
      body: JSON.stringify({
        username: String(data.username || "").trim(),
        bio: String(data.bio || "").trim(),
        avatarUrl: String(data.avatarUrl || "").trim(),
        discoverable: Boolean(data.discoverable)
      })
    });
    state.profileDraft = profileDraftFromUser(state.user);
    showToast("Profile saved", "Your profile has been updated.", "success");
    renderApp();
  }

  async function updateLocation() {
    const form = document.getElementById("location-form");
    const data = readFormData(form);
    state.user = await apiRequest("/api/auth/location", {
      method: "PUT",
      body: JSON.stringify({
        latitude: parseMaybeNumber(data.latitude),
        longitude: parseMaybeNumber(data.longitude),
        discoverable: Boolean(data.discoverable)
      })
    });
    state.profileDraft = profileDraftFromUser(state.user);
    showToast("Location updated", "Nearby discovery can now use your coordinates.", "success");
    await loadNearby();
    renderApp();
  }

  function fillLocationInto(form) {
    if (!navigator.geolocation) throw new Error("Geolocation is not available in this browser.");
    navigator.geolocation.getCurrentPosition(
      (position) => {
        const lat = form.querySelector("[name='latitude']");
        const lng = form.querySelector("[name='longitude']");
        if (lat && lng) {
          lat.value = String(position.coords.latitude);
          lng.value = String(position.coords.longitude);
        }
        showToast("Location captured", "Coordinates filled from your browser.", "success");
      },
      (error) => showToast("Location unavailable", error.message || "Unable to read browser location.", "warning"),
      { enableHighAccuracy: false, timeout: 10000, maximumAge: 300000 }
    );
  }

  async function clearChat() {
    const chat = activeChat();
    if (!chat) return;
    if (!confirm("Clear this chat for everyone in the conversation?")) return;
    await apiRequest(`/api/chats/${encodeURIComponent(chat.id)}/clear`, { method: "POST" });
    state.messagesByChat[chat.id] = [];
    state.pagerByChat[chat.id] = { hasMore: false, before: "" };
    showToast("Chat cleared", "Messages were removed from this conversation.", "info");
    renderContentBody();
  }

  async function blockUser() {
    const peer = activePeer();
    if (!peer) {
      showToast("Block unavailable", "Open a one-to-one chat first.", "warning");
      return;
    }
    if (!confirm(`Block @${peer.username}?`)) return;
    await apiRequest("/api/moderation/block", {
      method: "POST",
      body: JSON.stringify({ targetId: peer.id })
    });
    showToast("User blocked", "You will no longer see requests or chats from them.", "info");
    await loadAll();
  }

  async function reportUser() {
    const peer = activePeer();
    if (!peer) {
      showToast("Report unavailable", "Open a one-to-one chat first.", "warning");
      return;
    }
    const reason = prompt(`Report @${peer.username} for:`);
    if (!reason || !reason.trim()) return;
    await apiRequest("/api/moderation/report", {
      method: "POST",
      body: JSON.stringify({ targetId: peer.id, reason: reason.trim() })
    });
    showToast("Report submitted", "Thanks for helping keep the space safe.", "success");
  }

  function activePeer() {
    const chat = activeChat();
    const detail = chat ? state.chatDetails[chat.id] : null;
    return directPeer(detail);
  }

  async function loadMoreMessages(chatId) {
    const messages = state.messagesByChat[chatId] || [];
    const oldest = messages[0];
    if (!oldest) return;
    const list = document.getElementById("message-list");
    const previousHeight = list ? list.scrollHeight : 0;
    const previousTop = list ? list.scrollTop : 0;
    await loadMessages(chatId, { before: oldest.sentAt, appendOlder: true, silent: true });
    renderContentBody();
    const nextList = document.getElementById("message-list");
    if (nextList) {
      nextList.scrollTop = nextList.scrollHeight - previousHeight + previousTop;
    }
  }

  async function maybeMarkRead(chatId) {
    const messages = state.messagesByChat[chatId] || [];
    const last = [...messages].reverse().find((message) => message.senderId !== state.user?.id);
    if (!last) return;
    if (!sendSocketEvent("message.read", { chatId, messageId: last.id })) {
      await apiRequest(`/api/chats/${encodeURIComponent(chatId)}/messages/read`, {
        method: "PUT",
        body: JSON.stringify({ chatId, messageId: last.id })
      });
    }
    const chat = state.chats.find((item) => item.id === chatId);
    if (chat) {
      chat.unreadCount = 0;
      syncAppStatsFromState();
      if (state.view === "chats") {
        renderSidebarList();
      }
    }
  }

  function scrollToBottom(force = false) {
    const list = document.getElementById("message-list");
    if (!list) return;
    if (!force) {
      const nearBottom = list.scrollHeight - list.scrollTop - list.clientHeight < 140;
      if (!nearBottom) return;
    }
    requestAnimationFrame(() => {
      list.scrollTop = list.scrollHeight;
    });
  }

  function renderCallOverlay() {
    if (!dom.callOverlay || !dom.callTitle || !dom.callStatus) {
      return;
    }
    dom.callTitle.textContent = state.call.title;
    dom.callStatus.textContent = state.call.message;
    dom.callOverlay.classList.toggle("is-ringing", state.call.incoming && !state.call.active);
    const accept = dom.callOverlay.querySelector("[data-action='accept-call']");
    const decline = dom.callOverlay.querySelector("[data-action='decline-call']");
    const mute = dom.callOverlay.querySelector("[data-action='mute-call']");
    const camera = dom.callOverlay.querySelector("[data-action='camera-call']");
    const end = dom.callOverlay.querySelector("[data-action='end-call']");
    if (!accept || !decline || !mute || !camera || !end) {
      return;
    }
    if (state.call.incoming && !state.call.active) {
      accept.classList.remove("hidden");
      decline.classList.remove("hidden");
      mute.classList.add("hidden");
      camera.classList.add("hidden");
      end.classList.add("hidden");
    } else if (state.call.active) {
      accept.classList.add("hidden");
      decline.classList.add("hidden");
      mute.classList.remove("hidden");
      camera.classList.remove("hidden");
      end.classList.remove("hidden");
      mute.textContent = state.call.muted ? "Unmute" : "Mute";
      camera.textContent = state.call.cameraOff ? "Camera on" : "Camera off";
    } else {
      [accept, decline, mute, camera, end].forEach((button) => button.classList.add("hidden"));
    }
    if (!state.call.active && !state.call.incoming) {
      dom.callOverlay.classList.add("hidden");
      dom.callOverlay.setAttribute("aria-hidden", "true");
    } else {
      dom.callOverlay.classList.remove("hidden");
      dom.callOverlay.setAttribute("aria-hidden", "false");
    }
  }

  async function startCall(mode) {
    const peer = activePeer();
    const chat = activeChat();
    if (!peer || !chat) {
      showToast("Calls are one-to-one only", "Open a direct chat to start a call.", "warning");
      return;
    }
    if (!state.socketAuthed) {
      showToast("Socket offline", "Call signaling needs a live connection.", "warning");
      return;
    }
    if (state.call.active) {
      await endCall("Call already active", false);
    }
    const localStream = await navigator.mediaDevices.getUserMedia({ audio: true, video: mode === "video" });
    const remoteStream = new MediaStream();
    const pc = createPeerConnection(peer.id, chat.id);
    localStream.getTracks().forEach((track) => pc.addTrack(track, localStream));
    pc.ontrack = (event) => {
      event.streams[0].getTracks().forEach((track) => remoteStream.addTrack(track));
      dom.remoteVideo.srcObject = remoteStream;
    };
    state.call = {
      active: true,
      incoming: false,
      mode,
      status: "calling",
      title: `Calling @${peer.username}`,
      message: "Waiting for answer...",
      chatId: chat.id,
      remoteUserId: peer.id,
      incomingOffer: null,
      peerConnection: pc,
      localStream,
      remoteStream,
      muted: false,
      cameraOff: false
    };
    dom.localVideo.srcObject = localStream;
    renderCallOverlay();
    const offer = await pc.createOffer();
    await pc.setLocalDescription(offer);
    sendSocketEvent("call.offer", { toUserId: peer.id, chatId: chat.id, mode, sdp: offer.sdp });
  }

  async function acceptIncomingCall() {
    const incoming = state.call.incomingOffer;
    if (!incoming) return;
    const mode = incoming.mode || "video";
    const localStream = await navigator.mediaDevices.getUserMedia({ audio: true, video: mode === "video" });
    const remoteStream = new MediaStream();
    const pc = createPeerConnection(incoming.fromUserId, incoming.chatId);
    localStream.getTracks().forEach((track) => pc.addTrack(track, localStream));
    pc.ontrack = (event) => {
      event.streams[0].getTracks().forEach((track) => remoteStream.addTrack(track));
      dom.remoteVideo.srcObject = remoteStream;
    };
    state.call.active = true;
    state.call.incoming = false;
    state.call.status = "live";
    state.call.title = `In call with @${userName(incoming.fromUserId, incoming.chatId)}`;
    state.call.message = "Connected";
    state.call.chatId = incoming.chatId;
    state.call.remoteUserId = incoming.fromUserId;
    state.call.peerConnection = pc;
    state.call.localStream = localStream;
    state.call.remoteStream = remoteStream;
    dom.localVideo.srcObject = localStream;
    renderCallOverlay();
    await pc.setRemoteDescription({ type: "offer", sdp: incoming.sdp });
    const answer = await pc.createAnswer();
    await pc.setLocalDescription(answer);
    sendSocketEvent("call.answer", { toUserId: incoming.fromUserId, chatId: incoming.chatId, mode, sdp: answer.sdp });
  }

  async function declineIncomingCall() {
    const incoming = state.call.incomingOffer;
    if (incoming) {
      sendSocketEvent("call.end", { toUserId: incoming.fromUserId, chatId: incoming.chatId });
    }
    await endCall("Call declined", false);
  }

  async function endCall(message, notifyRemote = true) {
    if (notifyRemote && state.call.remoteUserId) {
      sendSocketEvent("call.end", { toUserId: state.call.remoteUserId, chatId: state.call.chatId });
    }
    if (state.call.peerConnection) {
      try { state.call.peerConnection.close(); } catch {}
    }
    if (state.call.localStream) {
      state.call.localStream.getTracks().forEach((track) => track.stop());
    }
    state.call = {
      active: false,
      incoming: false,
      mode: "video",
      status: "idle",
      title: "No active call",
      message: message || "Waiting for a call",
      chatId: "",
      remoteUserId: "",
      incomingOffer: null,
      peerConnection: null,
      localStream: null,
      remoteStream: null,
      muted: false,
      cameraOff: false
    };
    renderCallOverlay();
  }

  function toggleMute() {
    if (!state.call.localStream) return;
    state.call.muted = !state.call.muted;
    state.call.localStream.getAudioTracks().forEach((track) => { track.enabled = !state.call.muted; });
    renderCallOverlay();
  }

  function toggleCamera() {
    if (!state.call.localStream) return;
    state.call.cameraOff = !state.call.cameraOff;
    state.call.localStream.getVideoTracks().forEach((track) => { track.enabled = !state.call.cameraOff; });
    renderCallOverlay();
  }

  function createPeerConnection(remoteUserId, chatId) {
    const pc = new RTCPeerConnection({ iceServers: CALL_ICE_SERVERS });
    pc.onicecandidate = (event) => {
      if (event.candidate) {
        sendSocketEvent("call.ice", { toUserId: remoteUserId, chatId, candidate: event.candidate });
      }
    };
    pc.onconnectionstatechange = () => {
      if (["failed", "disconnected", "closed"].includes(pc.connectionState)) {
        endCall("Connection ended", false).catch(reportError);
      }
    };
    return pc;
  }

  function connectSocket() {
    if (state.socket && [WebSocket.OPEN, WebSocket.CONNECTING].includes(state.socket.readyState)) {
      return;
    }
    state.disconnectRequested = false;
    state.socketReady = false;
    state.socketAuthed = false;
    renderConnectionStatus("warn", "Connecting");
    const socket = new WebSocket(`${window.location.origin.replace(/^http/, "ws")}${WS_PATH}`);
    state.socket = socket;
    socket.onopen = () => {
      state.socketReady = true;
      renderConnectionStatus("warn", "Authenticating");
      sendSocketEvent("auth", { token: state.token });
      startSocketPing();
    };
    socket.onmessage = (event) => handleSocketMessage(event.data);
    socket.onerror = () => renderConnectionStatus("warn", "Socket error");
    socket.onclose = () => {
      state.socketReady = false;
      state.socketAuthed = false;
      stopSocketTimers();
      renderConnectionStatus("off", "Offline");
      if (state.view === "home") {
        renderSidebarList();
        renderContentHeader();
        renderContentBody();
      }
      if (!state.disconnectRequested && state.token) {
        scheduleReconnect();
      }
    };
  }

  function closeSocket() {
    if (state.socket) {
      try { state.socket.close(); } catch {}
    }
    state.socket = null;
    state.socketReady = false;
    state.socketAuthed = false;
  }

  function scheduleReconnect() {
    clearTimeout(state.reconnectTimer);
    state.reconnectTimer = setTimeout(() => {
      if (state.token && !state.disconnectRequested) {
        connectSocket();
      }
    }, 3000);
  }

  function startSocketPing() {
    clearInterval(state.pingTimer);
    state.pingTimer = setInterval(() => {
      if (state.socketReady && state.socketAuthed) {
        sendSocketEvent("ping", { timestamp: Date.now() });
      }
    }, 25000);
  }

  function stopSocketTimers() {
    clearTimeout(state.reconnectTimer);
    clearInterval(state.pingTimer);
  }

  function sendSocketEvent(type, payload) {
    if (!state.socket || state.socket.readyState !== WebSocket.OPEN || (type !== "auth" && !state.socketAuthed)) {
      return false;
    }
    try {
      state.socket.send(JSON.stringify({ type, ...payload }));
      return true;
    } catch {
      return false;
    }
  }

  function handleSocketMessage(raw) {
    let event;
    try {
      event = JSON.parse(raw);
    } catch {
      return;
    }
    const type = event.type || "";
    const data = event.data || {};
    if (type === "auth.ok") {
      state.socketAuthed = true;
      renderConnectionStatus("ok", "Live");
      if (state.view === "home") {
        renderApp();
      }
      return;
    }
    if (type === "error") {
      showToast("Realtime error", data.message || "Socket event failed.", "warning");
      return;
    }
    if (type === "pong") {
      return;
    }
    if (type === "presence.update") {
      if (data.userId) {
        state.onlineUsers[data.userId] = Boolean(data.online);
        renderSidebarList();
        renderContentHeader();
      }
      return;
    }
    if (type === "chat.request.received") {
      state.requests.incoming = [data, ...state.requests.incoming.filter((item) => item.id !== data.id)];
      state.requestTab = "incoming";
      state.selectedRequestId = data.id || state.selectedRequestId;
      syncAppStatsFromState();
      showToast("Chat request received", `@${data.senderUsername} wants to connect.`, "info");
      if (state.view === "requests") {
        renderApp();
      }
      return;
    }
    if (type === "chat.request.accepted") {
      showToast("Request accepted", `@${data.receiverUsername} accepted your request.`, "success");
      loadAll().catch(reportError);
      return;
    }
    if (type === "chat.request.rejected") {
      showToast("Request rejected", `@${data.receiverUsername} declined the request.`, "info");
      loadRequests().catch(reportError);
      return;
    }
    if (type === "chat.message") {
      applyIncomingMessage(data);
      return;
    }
    if (type === "chat.typing") {
      state.typingByChat[data.chatId] = state.typingByChat[data.chatId] || {};
      state.typingByChat[data.chatId][data.userId] = Boolean(data.typing);
      if (state.view === "chats" && state.activeChatId === data.chatId) {
        if (data.userId !== state.user?.id) {
          const typingEl = document.getElementById("typing-line");
          if (typingEl) {
            typingEl.textContent = typingLine(data.chatId);
          }
        }
      }
      return;
    }
    if (type === "chat.read") {
      handleReadReceipt(data);
      return;
    }
    if (type === "chat.reaction") {
      const messages = state.messagesByChat[data.chatId] || [];
      const message = messages.find((item) => item.id === data.messageId);
      if (message) {
        message.reactions = data.reactions || [];
        if (state.view === "chats" && state.activeChatId === data.chatId) {
          renderContentBody();
        }
      }
      return;
    }
    if (type === "call.signal") {
      handleCallSignal(data);
    }
  }

  function handleCallSignal(data) {
    if (!data?.type) return;
    if (data.type === "call.offer") {
      if (state.call.active || state.call.incoming) {
        sendSocketEvent("call.end", { toUserId: data.fromUserId, chatId: data.chatId });
        return;
      }
      state.call = {
        ...state.call,
        active: false,
        incoming: true,
        mode: data.mode || "video",
        status: "ringing",
        title: `Incoming call from @${userName(data.fromUserId, data.chatId)}`,
        message: "Tap accept to join",
        chatId: data.chatId,
        remoteUserId: data.fromUserId,
        incomingOffer: data
      };
      showToast("Incoming call", `@${userName(data.fromUserId, data.chatId)} is calling. Accept to join or decline to ignore.`, "warning");
      if (state.notificationsEnabled && typeof Notification !== "undefined") {
        try {
          new Notification("VeilChat incoming call", {
            body: `Incoming call from @${userName(data.fromUserId, data.chatId)}`
          });
        } catch {}
      }
      renderCallOverlay();
      return;
    }
    if (data.type === "call.answer" && state.call.peerConnection) {
      state.call.peerConnection.setRemoteDescription({ type: "answer", sdp: data.sdp }).catch(reportError);
      state.call.status = "live";
      state.call.message = "Connected";
      renderCallOverlay();
      return;
    }
    if (data.type === "call.ice" && state.call.peerConnection && data.candidate) {
      state.call.peerConnection.addIceCandidate(data.candidate).catch(reportError);
      return;
    }
    if (data.type === "call.end") {
      endCall("Call ended", false).catch(reportError);
    }
  }

  function applyIncomingMessage(message) {
    const chatId = message.chatId;
    const current = state.messagesByChat[chatId] || [];
    const normalized = {
      ...message,
      status: message.senderId === state.user?.id ? message.status : "delivered",
      deliveredAt: message.senderId === state.user?.id ? message.deliveredAt : message.sentAt
    };
    const index = current.findIndex((item) => item.id === message.id);
    if (index >= 0) current[index] = { ...current[index], ...normalized };
    else current.push(normalized);
    state.messagesByChat[chatId] = current.sort((a, b) => timeValue(a.sentAt) - timeValue(b.sentAt));
    updateChatSummary(normalized);
    if (state.view === "chats" && state.activeChatId === chatId) {
      renderContentBody();
      maybeMarkRead(chatId).catch(reportError);
    } else {
      renderSidebarList();
      if (message.senderId !== state.user?.id) {
        showToast("New message", `${message.senderUsername}: ${truncate(message.content || message.fileName || "Attachment", 60)}`, "info");
      }
    }
    if (state.notificationsEnabled && typeof Notification !== "undefined" && !document.hidden && message.senderId !== state.user?.id) {
      if (document.hidden || state.activeChatId !== chatId) {
        try {
          new Notification("VeilChat", { body: `${message.senderUsername}: ${truncate(message.content || message.fileName || "Attachment", 80)}` });
        } catch {}
      }
    }
  }

  function updateChatSummary(message) {
    const chat = state.chats.find((item) => item.id === message.chatId);
    if (!chat) return;
    chat.lastMessagePreview = message.fileUrl ? (message.fileName || "Attachment") : (message.content || "Attachment");
    chat.lastActivityAt = message.sentAt;
    if (message.senderId !== state.user?.id && state.activeChatId !== chat.id) {
      chat.unreadCount = Number(chat.unreadCount || 0) + 1;
    }
    state.chats.sort((a, b) => timeValue(b.lastActivityAt) - timeValue(a.lastActivityAt));
    syncAppStatsFromState();
  }

  function handleReadReceipt(data) {
    const messages = state.messagesByChat[data.chatId] || [];
    const index = messages.findIndex((item) => item.id === data.messageId);
    if (index < 0 || data.userId === state.user?.id) return;
    for (let i = 0; i <= index; i += 1) {
      if (messages[i].senderId === state.user?.id) {
        messages[i].status = "read";
        messages[i].readAt = new Date().toISOString();
      }
    }
    if (state.view === "chats" && state.activeChatId === data.chatId) {
      renderContentBody();
    }
  }

  function onClick(event) {
    const actionEl = event.target.closest("[data-action]");
    const viewEl = event.target.closest("[data-view]");
    if (viewEl) {
      return switchView(viewEl.dataset.view || "chats");
    }
    if (!actionEl) return;
    const action = actionEl.dataset.action;
    if (action === "toggle-theme") return toggleTheme();
    if (action === "auth-tab") return switchAuthTab(actionEl.dataset.authTab || "login");
    if (action === "logout") return logout().catch(reportError);
    if (action === "go-nearby") return switchView("nearby");
    if (action === "refresh-chats") return loadChats().catch(reportError);
    if (action === "refresh-nearby") return loadNearby().catch(reportError);
    if (action === "refresh-requests") return loadRequests().catch(reportError);
    if (action === "refresh-home") return loadBootstrap().then(() => renderApp()).catch(reportError);
    if (action === "refresh-security") return loadBootstrap().then(() => renderApp()).catch(reportError);
    if (action === "refresh-profile") return renderApp();
    if (action === "copy-security-summary") return copySecuritySummary().catch(reportError);
    if (action === "fill-profile-location") return fillLocationInto(document.getElementById("location-form") || dom.registerForm);
    if (action === "fill-register-location") return fillLocationInto(dom.registerForm);
    if (action === "open-chat") return openChat(actionEl.dataset.chatId).catch(reportError);
    if (action === "select-nearby") {
      state.selectedNearbyUserId = actionEl.dataset.userId || "";
      queuePendingNearbyUser(state.selectedNearbyUserId);
      renderSidebarList();
      renderContentHeader();
      renderContentBody();
      return;
    }
    if (action === "toggle-group-user") {
      const id = actionEl.dataset.userId;
      if (state.groupSelection.has(id)) state.groupSelection.delete(id); else state.groupSelection.add(id);
      renderSidebarList();
      renderContentHeader();
      renderContentBody();
      return;
    }
    if (action === "open-request-target") {
      state.selectedNearbyUserId = actionEl.dataset.userId || "";
      queuePendingNearbyUser(state.selectedNearbyUserId);
      switchView("nearby");
      return;
    }
    if (action === "request-tab") {
      state.requestTab = actionEl.dataset.requestTab || "incoming";
      state.selectedRequestId = "";
      renderApp();
      return;
    }
    if (action === "select-request") {
      state.selectedRequestId = actionEl.dataset.requestId || "";
      renderSidebarList();
      renderContentHeader();
      renderContentBody();
      return;
    }
    if (action === "open-connected-chat") {
      return openNearbyChat(actionEl.dataset.userId || "", actionEl.dataset.chatId || "").catch(reportError);
    }
    if (action === "open-request-detail") {
      return openNearbyRequest(
        actionEl.dataset.userId || "",
        actionEl.dataset.requestId || "",
        actionEl.dataset.requestTab || "incoming"
      ).catch(reportError);
    }
    if (action === "reply-message") {
      return selectReplyTarget(actionEl.dataset.chatId || state.activeChatId, actionEl.dataset.messageId || "").catch(reportError);
    }
    if (action === "clear-reply") {
      return clearReplyTarget(actionEl.dataset.chatId || state.activeChatId);
    }
    if (action === "accept-request") return acceptRequest(actionEl.dataset.requestId || "").catch(reportError);
    if (action === "reject-request") return rejectRequest(actionEl.dataset.requestId || "").catch(reportError);
    if (action === "clear-chat") return clearChat().catch(reportError);
    if (action === "block-user") return blockUser().catch(reportError);
    if (action === "report-user") return reportUser().catch(reportError);
    if (action === "start-video-call") return startCall("video").catch(reportError);
    if (action === "start-audio-call") return startCall("audio").catch(reportError);
    if (action === "toggle-emoji-panel") return toggleEmojiPanel();
    if (action === "insert-emoji") return insertEmoji(actionEl.dataset.emoji || "");
    if (action === "attach-file") return dom.fileInput.click();
    if (action === "clear-pending-file") {
      state.pendingFile = null;
      if (dom.fileInput) {
        dom.fileInput.value = "";
      }
      renderContentBody();
      return;
    }
    if (action === "react-message") return reactMessage(actionEl.dataset.messageId || "", actionEl.dataset.emoji || "").catch(reportError);
    if (action === "load-more-messages") return loadMoreMessages(actionEl.dataset.chatId || "").catch(reportError);
    if (action === "enable-notifications") return enableNotifications().catch(reportError);
    if (action === "close-modal") return closeModal();
  }

  function onInput(event) {
    const target = event.target;
    if (!(target instanceof HTMLElement)) return;
    const authForm = target.closest(".auth-form");
    if (authForm) {
      validateAuthForm(authForm);
      return;
    }
    if (target.matches("[data-action='chat-search']")) {
      state.chatSearch = target.value;
      renderSidebarList();
      return;
    }
    if (target.matches("[data-action='nearby-search']")) {
      state.nearbyFilter = target.value;
      renderSidebarList();
      return;
    }
    if (target.matches("[data-action='nearby-radius']")) {
      state.nearbyRadius = Number(target.value) || 25;
      clearTimeout(state.nearbyTimer);
      state.nearbyTimer = setTimeout(() => loadNearby().catch(reportError), 240);
      renderSidebarControls();
      return;
    }
    if (target.matches("#composer-input")) {
      const chat = activeChat();
      if (!chat) return;
      state.messageDrafts[chat.id] = target.value;
      autoResize(target);
      startTyping(chat.id);
      return;
    }
    if (target.closest("#request-form")) {
      state.requestIntro = target.value;
      return;
    }
    if (target.closest("#group-form")) {
      state.groupTitle = target.value;
      return;
    }
    if (target.closest("#profile-form") || target.closest("#location-form")) {
      syncProfileDraftFromForm(target.closest("form"));
    }
  }

  function onChange(event) {
    const target = event.target;
    if (target === dom.fileInput) {
      state.pendingFile = target.files && target.files[0] ? target.files[0] : null;
      if (state.pendingFile) {
        showToast("File attached", state.pendingFile.name, "info");
        renderContentBody();
      }
      return;
    }
    if (target.closest("#profile-form") || target.closest("#location-form")) {
      syncProfileDraftFromForm(target.closest("form"));
    }
  }

  function onSubmit(event) {
    const form = event.target;
    if (!(form instanceof HTMLFormElement)) return;
    event.preventDefault();
    if (form.id === "login-form") {
      if (!validateAuthForm(form)) return;
      return submitLogin(form).catch((error) => handleAuthError(form, error));
    }
    if (form.id === "register-form") {
      if (!validateAuthForm(form)) return;
      return submitRegister(form).catch((error) => handleAuthError(form, error));
    }
    if (form.id === "composer-form") return sendMessage().catch(reportError);
    if (form.id === "request-form") return sendRequest().catch(reportError);
    if (form.id === "group-form") return createGroupChat().catch(reportError);
    if (form.id === "profile-form") return updateProfile().catch(reportError);
    if (form.id === "location-form") return updateLocation().catch(reportError);
  }

  function onKeydown(event) {
    if (event.key === "Escape") {
      hideEmojiPanel();
      closeModal();
    }
    if (event.target && event.target.id === "composer-input" && event.key === "Enter" && !event.shiftKey) {
      event.preventDefault();
      document.getElementById("composer-form")?.requestSubmit();
    }
  }

  function syncProfileDraftFromForm(form) {
    if (!form || !state.profileDraft) return;
    const data = readFormData(form);
    state.profileDraft = {
      ...state.profileDraft,
      username: String(data.username ?? state.profileDraft.username),
      bio: String(data.bio ?? state.profileDraft.bio),
      avatarUrl: String(data.avatarUrl ?? state.profileDraft.avatarUrl),
      discoverable: Boolean(data.discoverable),
      latitude: form.id === "location-form" ? parseMaybeNumber(data.latitude) : state.profileDraft.latitude,
      longitude: form.id === "location-form" ? parseMaybeNumber(data.longitude) : state.profileDraft.longitude
    };
  }

  async function submitLogin(form) {
    const data = readFormData(form);
    const response = await apiRequest("/api/auth/login", {
      method: "POST",
      body: JSON.stringify({ identifier: String(data.identifier || "").trim(), password: data.password })
    });
    establishSession(response);
    if (state.page === "auth") {
      queueFlashToast("Welcome back", response.message || "Login successful", "success");
      navigateToHomePage();
      return;
    }
    showToast("Welcome back", response.message || "Login successful", "success");
    await loadAll();
  }

  async function submitRegister(form) {
    const data = readFormData(form);
    const response = await apiRequest("/api/auth/register", {
      method: "POST",
      body: JSON.stringify({
        email: String(data.email || "").trim(),
        username: String(data.username || "").trim(),
        password: data.password,
        latitude: parseMaybeNumber(data.latitude),
        longitude: parseMaybeNumber(data.longitude),
        discoverable: Boolean(data.discoverable)
      })
    });
    establishSession(response);
    if (state.page === "auth") {
      queueFlashToast("Account created", response.message || "Registration successful", "success");
      navigateToHomePage();
      return;
    }
    showToast("Account created", response.message || "Registration successful", "success");
    await loadAll();
  }

  function establishSession(response) {
    state.token = response.token;
    state.user = response.user;
    state.authed = true;
    state.profileDraft = profileDraftFromUser(state.user);
    localStorage.setItem(TOKEN_KEY, state.token);
    state.onlineUsers[state.user.id] = true;
    if (state.page === "dashboard") {
      renderApp();
      connectSocket();
    }
  }

  async function logout() {
    state.disconnectRequested = true;
    try {
      if (state.token) {
        await apiRequest("/api/auth/logout", { method: "POST", skipUnauthorized: true });
      }
    } catch {
      // Ignore logout errors.
    }
    clearSession();
    queueFlashToast("Logged out", "Your session has been cleared.", "info");
    navigateToAuthPage();
  }

  function toggleEmojiPanel() {
    document.getElementById("emoji-panel")?.classList.toggle("hidden");
  }

  function hideEmojiPanel() {
    document.getElementById("emoji-panel")?.classList.add("hidden");
  }

  function insertEmoji(emoji) {
    const input = document.getElementById("composer-input");
    if (!input) return;
    const start = input.selectionStart || 0;
    const end = input.selectionEnd || 0;
    input.value = `${input.value.slice(0, start)}${emoji}${input.value.slice(end)}`;
    input.dispatchEvent(new Event("input", { bubbles: true }));
    input.focus();
    input.setSelectionRange(start + emoji.length, start + emoji.length);
    hideEmojiPanel();
  }

  function startTyping(chatId) {
    if (!state.socketAuthed) return;
    sendSocketEvent("typing", { chatId, typing: true });
    clearTimeout(state.typingTimer);
    state.typingTimer = setTimeout(() => stopTyping(chatId), 1200);
  }

  function stopTyping(chatId) {
    clearTimeout(state.typingTimer);
    if (chatId && state.socketAuthed) {
      sendSocketEvent("typing", { chatId, typing: false });
    }
  }

  function autoResize(textarea) {
    textarea.style.height = "auto";
    textarea.style.height = `${Math.min(textarea.scrollHeight, 180)}px`;
  }

  function reactMessage(messageId, emoji) {
    const chat = activeChat();
    if (!chat) return Promise.resolve();
    const current = state.reactionDrafts[messageId];
    const payload = { chatId: chat.id, messageId, emoji };
    if (current === emoji) {
      delete state.reactionDrafts[messageId];
      return sendReactionRemove(payload);
    }
    state.reactionDrafts[messageId] = emoji;
    return sendReactionAdd(payload);
  }

  function sendReactionAdd(payload) {
    if (sendSocketEvent("reaction.add", payload)) {
      return Promise.resolve();
    }
    return apiRequest("/api/reactions", { method: "POST", body: JSON.stringify(payload) });
  }

  function sendReactionRemove(payload) {
    if (sendSocketEvent("reaction.remove", payload)) {
      return Promise.resolve();
    }
    return apiRequest(`/api/reactions?chatId=${encodeURIComponent(payload.chatId)}&messageId=${encodeURIComponent(payload.messageId)}`, { method: "DELETE" });
  }

  function enableNotifications() {
    if (typeof Notification === "undefined") {
      showToast("Notifications unavailable", "This browser does not support notifications.", "warning");
      return Promise.resolve();
    }
    return Notification.requestPermission().then((permission) => {
      state.notificationsEnabled = permission === "granted";
      syncTopBarButtons();
      showToast(
        state.notificationsEnabled ? "Notifications enabled" : "Notifications blocked",
        state.notificationsEnabled ? "You will see desktop alerts for new messages." : "Desktop alerts remain off.",
        state.notificationsEnabled ? "success" : "warning"
      );
    });
  }

  function openModal(html) {
    if (!dom.modalLayer) {
      return;
    }
    dom.modalLayer.classList.remove("hidden");
    dom.modalLayer.innerHTML = html;
  }

  function closeModal() {
    if (!dom.modalLayer) {
      return;
    }
    dom.modalLayer.classList.add("hidden");
    dom.modalLayer.innerHTML = "";
  }

  function refreshAfterChatUpdate() {
    renderApp();
  }

  function reloadCurrentView() {
    renderApp();
  }

  window.__veilchat = {
    state,
    loadAll,
    openChat,
    reloadCurrentView
  };
})();
