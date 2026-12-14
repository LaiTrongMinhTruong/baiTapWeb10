document.addEventListener('DOMContentLoaded', async () => {
  const user = await Vaulta.requireAuth();
  if (!user) return;

  try {
    const [profile, sessions] = await Promise.all([
      Vaulta.apiFetch('/users/me'),
      Vaulta.apiFetch('/api/sessions')
    ]);

    Vaulta.hydrateNavbar(profile);
    document.getElementById('welcome-title').textContent = `Xin chào, ${profile.fullName}`;
    document.getElementById('dash-fullname').textContent = profile.fullName;
    document.getElementById('dash-email').textContent = profile.email;
    document.getElementById('dash-phone').textContent = profile.phone ? `Điện thoại: ${profile.phone}` : 'Chưa cập nhật số điện thoại';
    document.getElementById('dash-created-at').textContent = Vaulta.formatDateTime(profile.createdAt);
    Vaulta.renderAvatar(document.getElementById('dash-avatar'), profile);

    document.getElementById('stat-verified').innerHTML = profile.emailVerified
      ? '<span class="badge badge-success">Đã xác thực email</span>'
      : '<span class="badge badge-warning">Chưa xác thực email</span>';
    document.getElementById('stat-sessions').textContent = String(sessions.length);
    document.getElementById('stat-role').innerHTML = profile.role === 'ADMIN'
      ? '<span class="badge badge-primary">Quản trị viên (ADMIN)</span>'
      : '<span class="badge badge-neutral">Thành viên (USER)</span>';

    const listEl = document.getElementById('dash-sessions-list');
    if (!sessions.length) {
      listEl.innerHTML = '<div class="empty-state"><p class="empty-state-title">Chưa có phiên nào</p></div>';
    } else {
      listEl.innerHTML = sessions.slice(0, 3).map(s => `
        <div class="session-item ${s.current ? 'is-current' : ''}">
          <div>
            <div style="font-weight:600;display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
              <span>${Vaulta.escapeHtml(s.deviceLabel || 'Thiết bị không xác định')}</span>
              ${s.current ? '<span class="badge badge-primary">Thiết bị hiện tại</span>' : ''}
            </div>
            <div class="session-meta">
              IP: ${Vaulta.escapeHtml(s.ipAddress || '—')} · Dùng gần nhất: ${Vaulta.formatDateTime(s.lastUsedAt)}
            </div>
          </div>
        </div>
      `).join('');
    }

    document.getElementById('dashboard-loader').classList.add('hidden');
    document.getElementById('dashboard-content').classList.remove('hidden');
  } catch (err) {
    Vaulta.showToast(err.message, 'danger');
  }
});
