document.addEventListener('DOMContentLoaded', async () => {
  const user = await Vaulta.requireAuth();
  if (!user) return;

  await loadSessions();

  document.getElementById('refresh-sessions-btn').addEventListener('click', loadSessions);

  document.getElementById('logout-all-btn').addEventListener('click', async () => {
    const confirmed = await Vaulta.confirmAction({
      title: 'Đăng xuất khỏi tất cả thiết bị?',
      message: 'Mọi phiên đăng nhập trên tất cả thiết bị (bao gồm cả thiết bị hiện tại) sẽ bị thu hồi ngay lập tức.',
      confirmText: 'Đăng xuất tất cả',
      danger: true
    });
    if (!confirmed) return;

    const btn = document.getElementById('logout-all-btn');
    Vaulta.setButtonLoading(btn, true, 'Đang thu hồi...');
    try {
      await Vaulta.apiFetch('/auth/logout-all', { method: 'POST' });
      Vaulta.clearSession();
      window.location.replace('/login');
    } catch (err) {
      Vaulta.showToast(err.message, 'danger');
      Vaulta.setButtonLoading(btn, false);
    }
  });
});

async function loadSessions() {
  const loader = document.getElementById('security-loader');
  const content = document.getElementById('security-content');
  const listEl = document.getElementById('sessions-list');
  const countLabel = document.getElementById('sessions-count-label');

  try {
    const sessions = await Vaulta.apiFetch('/api/sessions');
    countLabel.textContent = `Hiện có ${sessions.length} phiên đang hoạt động.`;

    if (!sessions.length) {
      listEl.innerHTML = `
        <div class="empty-state">
          <p class="empty-state-title">Không có phiên đăng nhập nào đang hoạt động</p>
          <p>Các thiết bị đăng nhập mới sẽ hiển thị tại đây.</p>
        </div>`;
    } else {
      listEl.innerHTML = sessions.map(s => `
        <div class="session-item ${s.current ? 'is-current' : ''}">
          <div>
            <div style="font-weight:600;font-size:15px;display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
              <span>${Vaulta.escapeHtml(s.deviceLabel || 'Thiết bị không xác định')}</span>
              ${s.current ? '<span class="badge badge-primary">Thiết bị hiện tại</span>' : ''}
            </div>
            <div class="session-meta">
              IP: <strong>${Vaulta.escapeHtml(s.ipAddress || '—')}</strong>
              · Đăng nhập: ${Vaulta.formatDateTime(s.issuedAt)}
              · Dùng gần nhất: ${Vaulta.formatDateTime(s.lastUsedAt)}
              · Hết hạn: ${Vaulta.formatDateTime(s.expiresAt)}
            </div>
          </div>
          <div>
            <button type="button" class="btn btn-danger-outline btn-sm"
                    data-revoke-session="${s.id}" data-is-current="${s.current}">
              Đăng xuất thiết bị này
            </button>
          </div>
        </div>
      `).join('');

      listEl.querySelectorAll('[data-revoke-session]').forEach(btn => {
        btn.addEventListener('click', () => handleRevokeSession(btn));
      });
    }

    loader.classList.add('hidden');
    content.classList.remove('hidden');
  } catch (err) {
    Vaulta.showToast(err.message, 'danger');
  }
}

async function handleRevokeSession(btn) {
  const sessionId = btn.dataset.revokeSession;
  const isCurrent = btn.dataset.isCurrent === 'true';

  const confirmed = await Vaulta.confirmAction({
    title: isCurrent ? 'Đăng xuất thiết bị hiện tại?' : 'Thu hồi phiên thiết bị này?',
    message: isCurrent
      ? 'Bạn sẽ được đưa về trang đăng nhập sau khi đóng phiên hiện tại.'
      : 'Thiết bị này sẽ không thể tiếp tục truy cập tài khoản và phải đăng nhập lại.',
    confirmText: 'Đăng xuất thiết bị',
    danger: true
  });
  if (!confirmed) return;

  Vaulta.setButtonLoading(btn, true, 'Đang đóng...');
  try {
    await Vaulta.apiFetch(`/api/sessions/${sessionId}`, { method: 'DELETE' });
    if (isCurrent) {
      Vaulta.clearSession();
      window.location.replace('/login');
      return;
    }
    Vaulta.showToast('Đã thu hồi phiên đăng nhập trên thiết bị.', 'success');
    await loadSessions();
  } catch (err) {
    Vaulta.showToast(err.message, 'danger');
    Vaulta.setButtonLoading(btn, false);
  }
}
