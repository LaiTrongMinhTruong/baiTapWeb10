/**
 * Vaulta client-side auth & API helper.
 * Access token chỉ lưu trong bộ nhớ JS (closure), tuyệt đối không dùng localStorage/sessionStorage.
 * Khi tải lại trang hoặc access token hết hạn, tự động gọi POST /auth/refresh (cookie HttpOnly).
 */
window.Vaulta = (() => {
  let accessToken = null;
  let currentUser = null;
  let refreshInFlight = null;

  function setSession(token, user) {
    accessToken = token || null;
    if (user) {
      currentUser = user;
    }
  }

  function clearSession() {
    accessToken = null;
    currentUser = null;
  }

  function getUser() {
    return currentUser;
  }

  function getAccessToken() {
    return accessToken;
  }

  async function refreshAccessToken() {
    if (refreshInFlight) {
      return refreshInFlight;
    }
    refreshInFlight = (async () => {
      try {
        const res = await fetch('/auth/refresh', {
          method: 'POST',
          credentials: 'same-origin',
          headers: { 'X-Requested-With': 'XMLHttpRequest' }
        });
        if (!res.ok) {
          clearSession();
          return false;
        }
        const data = await res.json();
        setSession(data.token, data.user);
        return true;
      } catch {
        clearSession();
        return false;
      } finally {
        refreshInFlight = null;
      }
    })();
    return refreshInFlight;
  }

  async function apiFetch(url, options = {}, { retryOnAuthError = true } = {}) {
    const headers = new Headers(options.headers || {});
    headers.set('X-Requested-With', 'XMLHttpRequest');

    if (accessToken && !headers.has('Authorization')) {
      headers.set('Authorization', `Bearer ${accessToken}`);
    }
    if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
      headers.set('Content-Type', 'application/json');
    }

    const res = await fetch(url, {
      ...options,
      headers,
      credentials: 'same-origin'
    });

    if (res.status === 401 && retryOnAuthError && !url.startsWith('/auth/')) {
      const refreshed = await refreshAccessToken();
      if (refreshed) {
        return apiFetch(url, options, { retryOnAuthError: false });
      }
    }

    let payload = null;
    const contentType = res.headers.get('content-type') || '';
    if (contentType.includes('application/json')) {
      try {
        payload = await res.json();
      } catch {
        payload = null;
      }
    }

    if (!res.ok) {
      const err = new Error(payload?.message || 'Đã xảy ra lỗi khi xử lý yêu cầu.');
      err.status = res.status;
      err.code = payload?.code || payload?.error || 'REQUEST_FAILED';
      err.fieldErrors = payload?.fieldErrors || null;
      err.payload = payload;
      throw err;
    }

    return payload;
  }

  async function requireAuth({ adminOnly = false } = {}) {
    if (!accessToken) {
      const ok = await refreshAccessToken();
      if (!ok) {
        window.location.replace('/login');
        return null;
      }
    }

    if (!currentUser) {
      try {
        currentUser = await apiFetch('/users/me');
      } catch (err) {
        if (err.status === 403) {
          window.location.replace('/error/403');
          return null;
        }
        window.location.replace('/login');
        return null;
      }
    }

    if (adminOnly && currentUser.role !== 'ADMIN') {
      window.location.replace('/error/403');
      return null;
    }

    hydrateNavbar(currentUser);
    return currentUser;
  }

  async function redirectIfAuthenticated() {
    const ok = await refreshAccessToken();
    if (ok) {
      window.location.replace('/');
      return true;
    }
    return false;
  }

  function getInitials(fullName) {
    if (!fullName) return 'U';
    const parts = fullName.trim().split(/\s+/);
    if (parts.length === 1) return parts[0].substring(0, 2).toUpperCase();
    return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
  }

  function renderAvatar(container, user) {
    if (!container || !user) return;
    if (user.avatarUrl) {
      container.innerHTML = `<img src="${escapeHtml(user.avatarUrl)}" alt="${escapeHtml(user.fullName)}">`;
    } else {
      container.textContent = getInitials(user.fullName);
    }
  }

  function hydrateNavbar(user) {
    if (!user) return;
    document.querySelectorAll('[data-user-name]').forEach(el => {
      el.textContent = user.fullName;
    });
    document.querySelectorAll('[data-user-avatar]').forEach(el => {
      renderAvatar(el, user);
    });
    const isAdmin = user.role === 'ADMIN';
    document.querySelectorAll('[data-admin-only]').forEach(el => {
      el.classList.toggle('hidden', !isAdmin);
    });
  }

  async function logout() {
    try {
      await apiFetch('/auth/logout', { method: 'POST' }, { retryOnAuthError: false });
    } catch {
      // Bỏ qua lỗi mạng khi đăng xuất
    } finally {
      clearSession();
      window.location.replace('/login');
    }
  }

  function showToast(message, type = 'info') {
    let container = document.getElementById('toast-container');
    if (!container) {
      container = document.createElement('div');
      container.id = 'toast-container';
      container.className = 'toast-container';
      document.body.appendChild(container);
    }
    const toast = document.createElement('div');
    toast.className = `toast toast-${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => {
      toast.style.opacity = '0';
      toast.style.transition = 'opacity 0.2s ease';
      setTimeout(() => toast.remove(), 220);
    }, 4200);
  }

  function confirmAction({ title = 'Xác nhận thao tác', message = '', confirmText = 'Xác nhận', danger = true } = {}) {
    return new Promise((resolve) => {
      const backdrop = document.getElementById('confirm-modal');
      if (!backdrop) {
        resolve(true);
        return;
      }
      const titleEl = backdrop.querySelector('[data-modal-title]');
      const msgEl = backdrop.querySelector('[data-modal-message]');
      const okBtn = backdrop.querySelector('[data-modal-confirm]');
      const cancelBtn = backdrop.querySelector('[data-modal-cancel]');

      titleEl.textContent = title;
      msgEl.textContent = message;
      okBtn.textContent = confirmText;
      okBtn.className = danger ? 'btn btn-danger' : 'btn btn-primary';

      const close = (result) => {
        backdrop.classList.remove('open');
        okBtn.onclick = null;
        cancelBtn.onclick = null;
        backdrop.onclick = null;
        resolve(result);
      };

      okBtn.onclick = () => close(true);
      cancelBtn.onclick = () => close(false);
      backdrop.onclick = (e) => {
        if (e.target === backdrop) close(false);
      };
      backdrop.classList.add('open');
    });
  }

  function setButtonLoading(button, loading, loadingText = 'Đang xử lý...') {
    if (!button) return;
    if (loading) {
      if (!button.dataset.originalHtml) {
        button.dataset.originalHtml = button.innerHTML;
      }
      button.disabled = true;
      button.innerHTML = `<span class="spinner" aria-hidden="true"></span><span>${escapeHtml(loadingText)}</span>`;
    } else {
      button.disabled = false;
      if (button.dataset.originalHtml) {
        button.innerHTML = button.dataset.originalHtml;
      }
    }
  }

  function clearFormErrors(form) {
    if (!form) return;
    form.querySelectorAll('.is-invalid').forEach(el => el.classList.remove('is-invalid'));
    form.querySelectorAll('.field-error').forEach(el => {
      el.textContent = '';
      el.classList.remove('visible');
    });
    const alertEl = form.querySelector('[data-form-alert]');
    if (alertEl) {
      alertEl.textContent = '';
      alertEl.className = 'form-alert';
    }
  }

  function showFormAlert(form, message, type = 'danger') {
    const alertEl = form?.querySelector('[data-form-alert]');
    if (!alertEl) return;
    alertEl.textContent = message;
    alertEl.className = `form-alert alert-${type} visible`;
  }

  function showFieldErrors(form, fieldErrors) {
    if (!form || !fieldErrors) return;
    Object.entries(fieldErrors).forEach(([field, msg]) => {
      const input = form.querySelector(`[name="${field}"]`);
      const errEl = form.querySelector(`[data-error-for="${field}"]`);
      if (input) input.classList.add('is-invalid');
      if (errEl) {
        errEl.textContent = msg;
        errEl.classList.add('visible');
      }
    });
  }

  function formatDateTime(iso) {
    if (!iso) return '—';
    try {
      return new Intl.DateTimeFormat('vi-VN', {
        day: '2-digit', month: '2-digit', year: 'numeric',
        hour: '2-digit', minute: '2-digit'
      }).format(new Date(iso));
    } catch {
      return iso;
    }
  }

  function escapeHtml(str) {
    if (str == null) return '';
    return String(str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function bindShellEvents() {
    document.querySelectorAll('[data-logout-btn]').forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.preventDefault();
        logout();
      });
    });

    const menuBtn = document.getElementById('mobile-menu-btn');
    const drawer = document.getElementById('mobile-drawer');
    if (menuBtn && drawer) {
      menuBtn.addEventListener('click', () => {
        drawer.classList.toggle('open');
      });
    }
  }

  document.addEventListener('DOMContentLoaded', bindShellEvents);

  return {
    setSession,
    clearSession,
    getUser,
    getAccessToken,
    refreshAccessToken,
    apiFetch,
    requireAuth,
    redirectIfAuthenticated,
    hydrateNavbar,
    renderAvatar,
    logout,
    showToast,
    confirmAction,
    setButtonLoading,
    clearFormErrors,
    showFormAlert,
    showFieldErrors,
    formatDateTime,
    escapeHtml
  };
})();
