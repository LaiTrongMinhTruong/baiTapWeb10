let currentPage = 0;
let currentKeyword = '';
let currentAdminId = null;

document.addEventListener('DOMContentLoaded', async () => {
  const user = await Vaulta.requireAuth({ adminOnly: true });
  if (!user) return;
  currentAdminId = user.id;

  await Promise.all([loadStats(), loadUsers(0)]);
  document.getElementById('admin-loader').classList.add('hidden');
  document.getElementById('admin-content').classList.remove('hidden');

  document.getElementById('user-search-form').addEventListener('submit', (e) => {
    e.preventDefault();
    currentKeyword = document.getElementById('user-search-input').value.trim();
    loadUsers(0);
  });

  document.getElementById('refresh-users-btn').addEventListener('click', () => {
    loadStats();
    loadUsers(currentPage);
  });

  document.getElementById('users-prev-btn').addEventListener('click', () => {
    if (currentPage > 0) loadUsers(currentPage - 1);
  });

  document.getElementById('users-next-btn').addEventListener('click', () => {
    loadUsers(currentPage + 1);
  });
});

async function loadStats() {
  try {
    const stats = await Vaulta.apiFetch('/api/admin/stats');
    document.getElementById('stat-total-users').textContent = String(stats.totalUsers);
    document.getElementById('stat-locked-users').textContent = String(stats.lockedUsers);
    document.getElementById('stat-active-tokens').textContent = String(stats.activeRefreshTokens);
    document.getElementById('stat-revoked-tokens').textContent = String(stats.revokedRefreshTokens);
  } catch (err) {
    Vaulta.showToast(err.message, 'danger');
  }
}

async function loadUsers(page) {
  try {
    const params = new URLSearchParams({ page: String(page), size: '10' });
    if (currentKeyword) params.set('keyword', currentKeyword);

    const data = await Vaulta.apiFetch(`/api/admin/users?${params.toString()}`);
    currentPage = data.page;

    const tbody = document.getElementById('users-table-body');
    if (!data.content.length) {
      tbody.innerHTML = `
        <tr>
          <td colspan="6">
            <div class="empty-state">
              <p class="empty-state-title">Không tìm thấy người dùng phù hợp</p>
              <p>Thử thay đổi từ khóa tìm kiếm.</p>
            </div>
          </td>
        </tr>`;
    } else {
      tbody.innerHTML = data.content.map(u => {
        const isSelf = u.id === currentAdminId;
        const avatarHtml = u.avatarUrl
          ? `<img src="${Vaulta.escapeHtml(u.avatarUrl)}" alt="${Vaulta.escapeHtml(u.fullName)}">`
          : Vaulta.escapeHtml(u.fullName.trim().charAt(0).toUpperCase());

        return `
          <tr>
            <td>
              <div style="display:flex;align-items:center;gap:10px;">
                <span class="avatar">${avatarHtml}</span>
                <div>
                  <div style="font-weight:600;">${Vaulta.escapeHtml(u.fullName)}</div>
                  <div style="font-size:12.5px;color:var(--text-muted);">${Vaulta.escapeHtml(u.email)}</div>
                </div>
              </div>
            </td>
            <td>
              <span class="badge ${u.role === 'ADMIN' ? 'badge-primary' : 'badge-neutral'}">${u.role}</span>
            </td>
            <td>
              <div style="display:flex;gap:6px;flex-wrap:wrap;">
                ${u.locked
                  ? '<span class="badge badge-danger">Đang khóa</span>'
                  : '<span class="badge badge-success">Hoạt động</span>'}
                ${u.emailVerified
                  ? '<span class="badge badge-neutral">Đã xác thực</span>'
                  : '<span class="badge badge-warning">Chưa xác thực</span>'}
              </div>
            </td>
            <td><strong>${u.activeSessionsCount ?? 0}</strong> phiên</td>
            <td>${Vaulta.formatDateTime(u.createdAt)}</td>
            <td style="text-align:right;white-space:nowrap;">
              <div style="display:inline-flex;gap:6px;">
                ${(u.activeSessionsCount ?? 0) > 0 ? `
                  <button type="button" class="btn btn-secondary btn-sm"
                          data-revoke-user="${u.id}" data-user-email="${Vaulta.escapeHtml(u.email)}">
                    Thu hồi phiên
                  </button>` : ''}
                ${!isSelf ? `
                  <button type="button" class="btn ${u.locked ? 'btn-primary' : 'btn-danger-outline'} btn-sm"
                          data-toggle-lock="${u.id}" data-locked="${u.locked}" data-user-email="${Vaulta.escapeHtml(u.email)}">
                    ${u.locked ? 'Mở khóa' : 'Khóa'}
                  </button>` : '<span class="badge badge-neutral">Bạn</span>'}
              </div>
            </td>
          </tr>
        `;
      }).join('');

      tbody.querySelectorAll('[data-toggle-lock]').forEach(btn => {
        btn.addEventListener('click', () => handleToggleLock(btn));
      });
      tbody.querySelectorAll('[data-revoke-user]').forEach(btn => {
        btn.addEventListener('click', () => handleRevokeUserTokens(btn));
      });
    }

    const totalPages = Math.max(data.totalPages, 1);
    document.getElementById('users-pagination-info').textContent =
      `Trang ${data.page + 1} / ${totalPages} · Tổng ${data.totalElements} tài khoản`;
    document.getElementById('users-prev-btn').disabled = data.first;
    document.getElementById('users-next-btn').disabled = data.last;
  } catch (err) {
    Vaulta.showToast(err.message, 'danger');
  }
}

async function handleToggleLock(btn) {
  const userId = btn.dataset.toggleLock;
  const currentlyLocked = btn.dataset.locked === 'true';
  const email = btn.dataset.userEmail;
  const nextLocked = !currentlyLocked;

  const confirmed = await Vaulta.confirmAction({
    title: nextLocked ? 'Khóa tài khoản người dùng?' : 'Mở khóa tài khoản?',
    message: nextLocked
      ? `Tài khoản ${email} sẽ bị khóa ngay lập tức và toàn bộ phiên đăng nhập đang hoạt động sẽ bị thu hồi.`
      : `Tài khoản ${email} sẽ được phép đăng nhập trở lại.`,
    confirmText: nextLocked ? 'Khóa tài khoản' : 'Mở khóa',
    danger: nextLocked
  });
  if (!confirmed) return;

  Vaulta.setButtonLoading(btn, true, 'Đang xử lý...');
  try {
    await Vaulta.apiFetch(`/api/admin/users/${userId}/lock`, {
      method: 'PATCH',
      body: JSON.stringify({ locked: nextLocked })
    });
    Vaulta.showToast(nextLocked ? `Đã khóa tài khoản ${email}.` : `Đã mở khóa tài khoản ${email}.`, 'success');
    await Promise.all([loadStats(), loadUsers(currentPage)]);
  } catch (err) {
    Vaulta.showToast(err.message, 'danger');
    Vaulta.setButtonLoading(btn, false);
  }
}

async function handleRevokeUserTokens(btn) {
  const userId = btn.dataset.revokeUser;
  const email = btn.dataset.userEmail;

  const confirmed = await Vaulta.confirmAction({
    title: 'Thu hồi toàn bộ phiên đăng nhập?',
    message: `Mọi phiên đăng nhập đang hoạt động của ${email} sẽ bị đóng ngay lập tức.`,
    confirmText: 'Thu hồi tất cả',
    danger: true
  });
  if (!confirmed) return;

  Vaulta.setButtonLoading(btn, true, 'Đang thu hồi...');
  try {
    const res = await Vaulta.apiFetch(`/api/admin/users/${userId}/tokens`, { method: 'DELETE' });
    Vaulta.showToast(res.message, 'success');
    await Promise.all([loadStats(), loadUsers(currentPage)]);
  } catch (err) {
    Vaulta.showToast(err.message, 'danger');
    Vaulta.setButtonLoading(btn, false);
  }
}
